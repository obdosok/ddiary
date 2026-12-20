package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.common.Clock
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.ActivityImportWrite
import com.ddiary.diary.ActivityImportWriteResult
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.activity.ActivityType
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightActivityRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val repository = SqlDelightActivityRepository(database, FixedActivityClock, UnconfinedTestDispatcher())

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun reimportOfAMinuteReplacesTheSampleAndKeepsOneRow() = runTest {
        repository.importBatch(listOf(ActivityImportWrite.Sample(sample(MINUTE, value = 70.0))))
        repository.importBatch(listOf(ActivityImportWrite.Sample(sample(MINUTE, value = 82.0))))

        assertEquals(listOf(82.0), repository.observeSamples(MINUTE, MINUTE).first().map { it.value })
        assertEquals(1L, count("activity_sample"))
    }

    @Test
    fun metricsAndSourcesKeepSeparateSamplesForTheSameMinute() = runTest {
        repository.importBatch(
            listOf(
                ActivityImportWrite.Sample(sample(MINUTE, value = 70.0)),
                ActivityImportWrite.Sample(sample(MINUTE, ActivityMetric.STEPS, value = 30.0)),
                ActivityImportWrite.Sample(sample(MINUTE, value = 90.0, source = "other")),
            ),
        )

        assertEquals(3, repository.observeSamples(MINUTE, MINUTE).first().size)
        assertEquals(
            listOf("heart_rate", "heart_rate", "steps"),
            repository.observeSamples(MINUTE, MINUTE).first().map { it.metric.code },
        )
    }

    @Test
    fun sampleReadsIncludeBothEdgesAndSkipOutsideMinutes() = runTest {
        val minutes = listOf(MINUTE - MS_PER_MINUTE, MINUTE, MINUTE + MS_PER_MINUTE, MINUTE + 2 * MS_PER_MINUTE)
        repository.importBatch(minutes.map { ActivityImportWrite.Sample(sample(it, value = 60.0)) })

        val read = repository.observeSamples(MINUTE, MINUTE + MS_PER_MINUTE).first()

        assertEquals(listOf(MINUTE, MINUTE + MS_PER_MINUTE), read.map { it.minuteStart.utcEpochMs })
    }

    @Test
    fun sampleKeepsItsOffsetAndChannel() = runTest {
        val stored = sample(MINUTE, value = 71.5).copy(
            minuteStart = EventTime(MINUTE, 7_200),
            sourceChannel = "com.example.watch",
        )
        repository.importBatch(listOf(ActivityImportWrite.Sample(stored)))

        assertEquals(listOf(stored), repository.observeSamples(0, MINUTE).first())
    }

    @Test
    fun savedSessionRoundTripsAndUpdateKeepsProvenance() = runTest {
        repository.saveSession(manual("a", 1_000, 5_000).copy(note = "park"), updatedAtMs = 10)
        assertEquals(manual("a", 1_000, 5_000).copy(note = "park"), repository.findActiveById("a"))

        val edited = manual("a", 2_000, 6_000).copy(type = ActivityType.CYCLING, intensity = null, note = null)
        repository.updateSession(edited.copy(source = SourceId("tampered"), externalId = "x"), updatedAtMs = 20)

        assertEquals(edited, repository.findActiveById("a"))
    }

    @Test
    fun updateOfAMissingOrDeletedSessionWritesNothing() = runTest {
        repository.updateSession(manual("missing", 1_000, 2_000), updatedAtMs = 1)
        repository.saveSession(manual("a", 1_000, 5_000), updatedAtMs = 10)
        repository.deleteSession("a", deletedAtMs = 20)
        repository.updateSession(manual("a", 1_000, 9_000).copy(note = "late"), updatedAtMs = 30)

        assertNull(repository.findActiveById("missing"))
        assertEquals(5_000L, storedEnd("a"))
    }

    @Test
    fun deleteReportsWhetherAnActiveSessionWasFoundAndMarksUser() = runTest {
        repository.saveSession(manual("a", 1_000, 5_000), updatedAtMs = 10)

        assertTrue(repository.deleteSession("a", deletedAtMs = 20))
        assertFalse(repository.deleteSession("a", deletedAtMs = 30))
        assertFalse(repository.deleteSession("missing", deletedAtMs = 30))
        assertNull(repository.findActiveById("a"))
        assertEquals("user", storedDeletedBy("a"))
        assertEquals(20L, storedDeletedAt("a"))
    }

    @Test
    fun restoreBringsAUserDeletedSessionBackAndClearsOnlyTheUserMarker() = runTest {
        repository.saveSession(manual("a", 1_000, 5_000), updatedAtMs = 10)
        repository.deleteSession("a", deletedAtMs = 20)

        assertTrue(repository.restoreSession("a"))

        assertEquals(manual("a", 1_000, 5_000), repository.findActiveById("a"))
        assertEquals(listOf("a"), repository.observeSessions(0, 100_000).first().map { it.id })
        assertNull(storedDeletedAt("a"))
        assertNull(storedDeletedBy("a"))
        assertEquals(5_000L, rowLong("SELECT updated_at_ms FROM activity_session WHERE id = 'a'"))
    }

    @Test
    fun restoreOfANeverDeletedUnknownOrAlreadyRestoredSessionIsFalse() = runTest {
        repository.saveSession(manual("a", 1_000, 5_000), updatedAtMs = 10)

        assertFalse(repository.restoreSession("a"))
        assertFalse(repository.restoreSession("missing"))
        repository.deleteSession("a", deletedAtMs = 20)
        assertTrue(repository.restoreSession("a"))
        assertFalse(repository.restoreSession("a"))
        assertEquals(10L, rowLong("SELECT COUNT(*) * 10 FROM activity_session WHERE deleted_at_ms IS NULL"))
    }

    @Test
    fun restoreDoesNotResurrectASessionDeletedAtItsSource() = runTest {
        repository.importBatch(listOf(session(imported("src", "e-src", 1_000, 5_000), revision = 1)))
        repository.importBatch(
            listOf(ActivityImportWrite.SessionDeleted(SOURCE, "e-src", 2, updatedAtMs = 60, deletedAtMs = 60)),
        )

        assertFalse(repository.restoreSession("src"))

        assertNull(repository.findActiveById("src"))
        assertEquals("source", storedDeletedBy("src"))
        assertEquals(60L, storedDeletedAt("src"))
    }

    @Test
    fun hiddenImportedSessionStaysHiddenAfterAnUnchangedReimportAndIsVisibleAfterRestore() = runTest {
        val write = session(imported("imp", "e-imp", 1_000, 5_000), revision = 1)
        repository.importBatch(listOf(write))
        repository.deleteSession("imp", deletedAtMs = 20)

        val resent = repository.importBatch(listOf(write))

        val newer = repository.importBatch(listOf(session(imported("imp", "e-imp", 1_000, 6_000), revision = 2)))

        assertEquals(ActivityImportWriteResult(written = 0, ignored = 1), resent)
        assertEquals(ActivityImportWriteResult(written = 0, ignored = 1), newer)
        assertTrue(repository.observeSessions(0, 100_000).first().isEmpty())
        assertTrue(repository.restoreSession("imp"))
        assertEquals(listOf("imp"), repository.observeSessions(0, 100_000).first().map { it.id })
        assertEquals(5_000L, repository.findActiveById("imp")?.endUtcMs)
        val afterRestore = repository.importBatch(listOf(session(imported("imp", "e-imp", 1_000, 7_000), revision = 3)))
        assertEquals(1, afterRestore.written)
        assertEquals(7_000L, repository.findActiveById("imp")?.endUtcMs)
    }

    @Test
    fun reimportKeepsTheSessionIdAndUpdatesItsFields() = runTest {
        repository.importBatch(listOf(session(imported("first", "ext-1", 1_000, 5_000), revision = 1)))
        repository.importBatch(
            listOf(
                session(
                    imported("second", "ext-1", 2_000, 7_000)
                        .copy(type = ActivityType.RUNNING, intensity = ActivityIntensity.VIGOROUS),
                    revision = 2,
                ),
            ),
        )

        val read = repository.observeSessions(0, 100_000).first()
        assertEquals(1, read.size)
        val expected = imported("first", "ext-1", 2_000, 7_000)
            .copy(type = ActivityType.RUNNING, intensity = ActivityIntensity.VIGOROUS)
        assertEquals(expected, read.single())
    }

    @Test
    fun staleRevisionIsIgnored() = runTest {
        repository.importBatch(listOf(session(imported("a", "ext-1", 1_000, 5_000), revision = 3)))

        val result = repository.importBatch(listOf(session(imported("b", "ext-1", 1_000, 9_000), revision = 3)))

        assertEquals(ActivityImportWriteResult(written = 0, ignored = 1), result)
        assertEquals(5_000L, storedEnd("a"))
    }

    @Test
    fun userDeletedImportedSessionIsNotRestoredButASourceDeletedOneIs() = runTest {
        repository.importBatch(
            listOf(
                session(imported("user", "e-user", 1_000, 5_000), revision = 1),
                session(imported("src", "e-src", 1_000, 5_000), revision = 1),
            ),
        )
        repository.deleteSession("user", deletedAtMs = 50)
        val deleted = repository.importBatch(
            listOf(ActivityImportWrite.SessionDeleted(SOURCE, "e-src", 2, updatedAtMs = 60, deletedAtMs = 60)),
        )
        assertEquals(1, deleted.written)
        assertEquals("source", storedDeletedBy("src"))
        assertNull(repository.findActiveById("src"))

        val resent = repository.importBatch(
            listOf(
                session(imported("user", "e-user", 1_000, 6_000), revision = 5),
                session(imported("src", "e-src", 1_000, 6_000), revision = 5),
            ),
        )

        assertEquals(ActivityImportWriteResult(written = 1, ignored = 1), resent)
        assertNull(repository.findActiveById("user"))
        assertEquals(6_000L, repository.findActiveById("src")?.endUtcMs)
        assertNull(storedDeletedBy("src"))
    }

    @Test
    fun sourceDeleteIgnoresUnknownAndAlreadyDeletedSessions() = runTest {
        repository.importBatch(listOf(session(imported("a", "e-a", 1_000, 5_000), revision = 1)))
        repository.deleteSession("a", deletedAtMs = 20)

        val result = repository.importBatch(
            listOf(
                ActivityImportWrite.SessionDeleted(SOURCE, "e-a", 9, 30, 30),
                ActivityImportWrite.SessionDeleted(SOURCE, "unknown", 9, 30, 30),
            ),
        )

        assertEquals(ActivityImportWriteResult(written = 0, ignored = 2), result)
        assertEquals("user", storedDeletedBy("a"))
    }

    @Test
    fun sessionOverlapIncludesStraddlingAndTouchingAndSkipsOutsideAndDeleted() = runTest {
        val from = 10_000L
        val to = 20_000L
        listOf(
            manual("before", 1_000, 9_999),
            manual("touch-start", 1_000, 10_000),
            manual("straddle-start", 5_000, 12_000),
            manual("inside", 12_000, 15_000),
            manual("straddle-end", 18_000, 25_000),
            manual("touch-end", 20_000, 30_000),
            manual("after", 20_001, 30_000),
            manual("covering", 1_000, 90_000),
            manual("gone", 12_000, 15_000),
        ).forEach { repository.saveSession(it, updatedAtMs = 1) }
        repository.deleteSession("gone", deletedAtMs = 2)

        val ids = repository.observeSessions(from, to).first().map { it.id }

        assertEquals(
            listOf("covering", "touch-start", "straddle-start", "inside", "straddle-end", "touch-end"),
            ids,
        )
    }

    @Test
    fun sessionsWithTheSameStartAreOrderedById() = runTest {
        listOf("b", "a", "c").forEach { repository.saveSession(manual(it, 1_000, 2_000), updatedAtMs = 1) }

        assertEquals(listOf("a", "b", "c"), repository.observeSessions(0, 5_000).first().map { it.id })
    }

    @Test
    fun failureInTheMiddleOfAnImportBatchLeavesNothingWritten() = runTest {
        driver.execute(null, "DROP INDEX activity_sample_source_metric_minute", 0)
        driver.execute(
            null,
            "CREATE TRIGGER fail_steps BEFORE INSERT ON activity_sample WHEN NEW.metric = 'steps' " +
                "BEGIN SELECT RAISE(ABORT, 'boom'); END",
            0,
        )
        val writes = listOf(
            ActivityImportWrite.Sample(sample(MINUTE, value = 70.0)),
            session(imported("a", "e-a", 1_000, 5_000), revision = 1),
            ActivityImportWrite.Sample(sample(MINUTE, ActivityMetric.STEPS, value = 5.0)),
        )

        assertFailsWith<Exception> { repository.importBatch(writes) }

        assertEquals(0L, count("activity_sample"))
        assertEquals(0L, count("activity_session"))
    }

    @Test
    fun unknownStoredTypeAndIntensityAreMappedInsteadOfCrashing() = runTest {
        driver.execute(null, "PRAGMA ignore_check_constraints = ON", 0)
        driver.execute(
            null,
            "INSERT INTO activity_session(id, timestamp_utc_ms, utc_offset_sec, source, updated_at_ms, " +
                "end_utc_ms, type, intensity) VALUES ('raw', 1000, 0, 'manual', 1, 2000, 'parkour', 'extreme')",
            0,
        )

        val read = repository.observeSessions(0, 5_000).first().single()

        assertEquals(ActivityType.OTHER, read.type)
        assertNull(read.intensity)
        assertEquals(read, repository.findActiveById("raw"))
    }

    private fun count(table: String): Long = rowLong("SELECT COUNT(*) FROM $table") ?: 0L

    private fun storedEnd(id: String): Long? = rowLong("SELECT end_utc_ms FROM activity_session WHERE id = '$id'")

    private fun storedDeletedAt(id: String): Long? =
        rowLong("SELECT deleted_at_ms FROM activity_session WHERE id = '$id'")

    private fun storedDeletedBy(id: String): String? =
        rowString("SELECT deleted_by FROM activity_session WHERE id = '$id'")

    private fun rowLong(sql: String): Long? = query(sql) { it.getLong(0) }

    private fun rowString(sql: String): String? = query(sql) { it.getString(0) }

    private fun <T> query(sql: String, read: (app.cash.sqldelight.db.SqlCursor) -> T?): T? {
        var result: T? = null
        driver.executeQuery(
            null,
            sql,
            { cursor ->
                if (cursor.next().value) result = read(cursor)
                app.cash.sqldelight.db.QueryResult.Unit
            },
            0,
        ).value
        return result
    }

    private fun sample(
        minute: Long,
        metric: ActivityMetric = ActivityMetric.HEART_RATE,
        value: Double,
        source: String = "manual",
    ) = ActivitySample(metric, EventTime(minute, 0), value, SourceId(source))

    private fun manual(id: String, start: Long, end: Long) = ActivitySession(
        id, EventTime(start, 0), end, ActivityType.WALKING, ActivityIntensity.LIGHT, null, SourceId.MANUAL, null,
    )

    private fun imported(id: String, externalId: String, start: Long, end: Long) = ActivitySession(
        id, EventTime(start, 0), end, ActivityType.WALKING, null, null, SOURCE, externalId,
    )

    private fun session(session: ActivitySession, revision: Long) =
        ActivityImportWrite.Session(session, sourceRevision = revision, updatedAtMs = 100)

    private companion object {
        const val MINUTE = 600_000L
        const val MS_PER_MINUTE = 60_000L
        val SOURCE = SourceId("health_connect")
    }
}

private object FixedActivityClock : Clock {
    override fun nowUtcEpochMs(): Long = 5_000

    override fun currentUtcOffsetSeconds(): Int = 0
}
