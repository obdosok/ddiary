package com.ddiary.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.SleepImportWrite
import com.ddiary.diary.SleepImportWriteResult
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepSession
import com.ddiary.domain.sleep.SleepStage
import com.ddiary.domain.sleep.SleepStageSpan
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

class SqlDelightSleepRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val repository = SqlDelightSleepRepository(LevelADatabase(driver), UnconfinedTestDispatcher())

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun sessionWithStagesAndOffsetRoundTrips() = runTest {
        val stored = night("a", "e-a", 1_000, 9_000).copy(
            start = EventTime(1_000, 7_200),
            stages = listOf(
                SleepStageSpan(SleepStage.LIGHT, 1_000, 3_000),
                SleepStageSpan(SleepStage.DEEP, 3_000, 4_000),
                SleepStageSpan(SleepStage.REM, 5_000, 9_000),
            ),
        )

        val result = repository.importBatch(listOf(write(stored, revision = 1)))

        assertEquals(SleepImportWriteResult(written = 1, ignored = 0), result)
        assertEquals(listOf(stored), repository.observeSessions(0, 100_000).first())
    }

    @Test
    fun sessionWithoutStagesReadsWithAnEmptyList() = runTest {
        repository.importBatch(listOf(write(night("a", "e-a", 1_000, 9_000), revision = 1)))

        assertEquals(emptyList(), repository.observeSessions(0, 100_000).first().single().stages)
    }

    @Test
    fun reimportReplacesTheStagesAsASetAndKeepsTheSessionId() = runTest {
        repository.importBatch(listOf(write(withStages("first", "e", SleepStage.LIGHT, SleepStage.DEEP), revision = 1)))

        repository.importBatch(listOf(write(withStages("second", "e", SleepStage.REM), revision = 2)))

        val read = repository.observeSessions(0, 100_000).first().single()
        assertEquals("first", read.id)
        assertEquals(listOf(SleepStage.REM), read.stages.map { it.stage })
        assertEquals(1L, count("sleep_stage"))
    }

    @Test
    fun reimportWithoutStagesClearsThem() = runTest {
        repository.importBatch(listOf(write(withStages("a", "e", SleepStage.LIGHT), revision = 1)))

        repository.importBatch(listOf(write(night("a", "e", 1_000, 9_000), revision = 2)))

        assertEquals(0L, count("sleep_stage"))
    }

    @Test
    fun idempotentReimportOfTheSameRevisionIsIgnoredAndKeepsOneCopy() = runTest {
        val input = write(withStages("a", "e", SleepStage.LIGHT, SleepStage.DEEP), revision = 1)
        repository.importBatch(listOf(input))

        val again = repository.importBatch(listOf(input))

        assertEquals(SleepImportWriteResult(written = 0, ignored = 1), again)
        assertEquals(1L, count("sleep_session"))
        assertEquals(2L, count("sleep_stage"))
    }

    @Test
    fun reimportWithoutARevisionRewritesStagesWithoutDuplicates() = runTest {
        val input = write(withStages("a", "e", SleepStage.LIGHT, SleepStage.DEEP), revision = null)
        repository.importBatch(listOf(input))
        repository.importBatch(listOf(input))

        assertEquals(1L, count("sleep_session"))
        assertEquals(2L, count("sleep_stage"))
    }

    @Test
    fun overlapIncludesStraddlingAndTouchingAndSkipsOutsideAndDeleted() = runTest {
        listOf(
            night("before", "e1", 1_000, 9_999),
            night("touch-start", "e2", 1_000, 10_000),
            night("straddle-start", "e3", 5_000, 12_000),
            night("inside", "e4", 12_000, 15_000),
            night("straddle-end", "e5", 18_000, 25_000),
            night("touch-end", "e6", 20_000, 30_000),
            night("after", "e7", 20_001, 30_000),
            night("covering", "e8", 1_000, 90_000),
            night("gone", "e9", 12_000, 15_000),
        ).forEach { repository.importBatch(listOf(write(it, revision = 1))) }
        repository.deleteSession("gone", deletedAtMs = 2)

        val ids = repository.observeSessions(10_000, 20_000).first().map { it.id }

        assertEquals(
            listOf("covering", "touch-start", "straddle-start", "inside", "straddle-end", "touch-end"),
            ids,
        )
    }

    @Test
    fun sessionsWithTheSameStartAreOrderedById() = runTest {
        listOf("b", "a", "c").forEach {
            repository.importBatch(listOf(write(night(it, "e-$it", 1_000, 2_000), revision = 1)))
        }

        assertEquals(listOf("a", "b", "c"), repository.observeSessions(0, 5_000).first().map { it.id })
    }

    @Test
    fun deleteReportsWhetherAnActiveSessionWasFoundAndMarksUser() = runTest {
        repository.importBatch(listOf(write(night("a", "e-a", 1_000, 5_000), revision = 1)))

        assertTrue(repository.deleteSession("a", deletedAtMs = 20))
        assertFalse(repository.deleteSession("a", deletedAtMs = 30))
        assertFalse(repository.deleteSession("missing", deletedAtMs = 30))
        assertTrue(repository.observeSessions(0, 100_000).first().isEmpty())
        assertEquals("user", storedDeletedBy("a"))
        assertEquals(20L, rowLong("SELECT deleted_at_ms FROM sleep_session WHERE id = 'a'"))
    }

    @Test
    fun userDeletedSessionIsNeverRestoredByAnImportEvenWithANewerRevision() = runTest {
        repository.importBatch(listOf(write(night("a", "e-a", 1_000, 5_000), revision = 1)))
        repository.deleteSession("a", deletedAtMs = 20)

        val resent = repository.importBatch(
            listOf(write(withStages("a", "e-a", SleepStage.DEEP), revision = 9)),
        )

        assertEquals(SleepImportWriteResult(written = 0, ignored = 1), resent)
        assertTrue(repository.observeSessions(0, 100_000).first().isEmpty())
        assertEquals("user", storedDeletedBy("a"))
        assertEquals(0L, count("sleep_stage"))
    }

    @Test
    fun sourceDeletedSessionIsHiddenThenRestoredWhenTheSourceSendsItAgain() = runTest {
        repository.importBatch(listOf(write(withStages("a", "e-a", SleepStage.LIGHT), revision = 1)))

        val deleted = repository.importBatch(listOf(sourceDelete("e-a", revision = 2)))

        assertEquals(1, deleted.written)
        assertEquals("source", storedDeletedBy("a"))
        assertTrue(repository.observeSessions(0, 100_000).first().isEmpty())

        val restored = repository.importBatch(listOf(write(withStages("a", "e-a", SleepStage.REM), revision = 3)))

        assertEquals(1, restored.written)
        assertNull(storedDeletedBy("a"))
        val stages = repository.observeSessions(0, 100_000).first().single().stages
        assertEquals(listOf(SleepStage.REM), stages.map { it.stage })
    }

    @Test
    fun sourceDeleteIgnoresUnknownAlreadyDeletedUserDeletedAndStaleSessions() = runTest {
        repository.importBatch(
            listOf(
                write(night("user", "e-user", 1_000, 5_000), revision = 1),
                write(night("stale", "e-stale", 1_000, 5_000), revision = 5),
            ),
        )
        repository.deleteSession("user", deletedAtMs = 20)

        val result = repository.importBatch(
            listOf(
                sourceDelete("e-user", revision = 9),
                sourceDelete("unknown", revision = 9),
                sourceDelete("e-stale", revision = 5),
            ),
        )

        assertEquals(SleepImportWriteResult(written = 0, ignored = 3), result)
        assertEquals("user", storedDeletedBy("user"))
        assertEquals(listOf("stale"), repository.observeSessions(0, 100_000).first().map { it.id })
    }

    @Test
    fun failureInTheMiddleOfAnImportBatchLeavesNothingWritten() = runTest {
        driver.execute(
            null,
            "CREATE TRIGGER fail_rem BEFORE INSERT ON sleep_stage WHEN NEW.stage = 'rem' " +
                "BEGIN SELECT RAISE(ABORT, 'boom'); END",
            0,
        )
        val writes = listOf(
            write(withStages("a", "e-a", SleepStage.LIGHT), revision = 1),
            write(withStages("b", "e-b", SleepStage.REM), revision = 1),
        )

        assertFailsWith<Exception> { repository.importBatch(writes) }

        assertEquals(0L, count("sleep_session"))
        assertEquals(0L, count("sleep_stage"))
    }

    @Test
    fun unknownStoredStageCodeReadsAsUnknown() = runTest {
        repository.importBatch(listOf(write(night("a", "e-a", 1_000, 5_000), revision = 1)))
        driver.execute(
            null,
            "INSERT INTO sleep_stage(session_id, stage, start_utc_ms, end_utc_ms) VALUES ('a', 'astral', 1000, 2000)",
            0,
        )

        val read = repository.observeSessions(0, 100_000).first().single()

        assertEquals(listOf(SleepStageSpan(SleepStage.UNKNOWN, 1_000, 2_000)), read.stages)
    }

    private fun count(table: String): Long = rowLong("SELECT COUNT(*) FROM $table") ?: 0L

    private fun storedDeletedBy(id: String): String? =
        query("SELECT deleted_by FROM sleep_session WHERE id = '$id'") { it.getString(0) }

    private fun rowLong(sql: String): Long? = query(sql) { it.getLong(0) }

    private fun <T> query(sql: String, read: (SqlCursor) -> T?): T? {
        var result: T? = null
        driver.executeQuery(
            null,
            sql,
            { cursor ->
                if (cursor.next().value) result = read(cursor)
                QueryResult.Unit
            },
            0,
        ).value
        return result
    }

    private fun night(id: String, externalId: String, start: Long, end: Long) =
        SleepSession(id, EventTime(start, 0), end, emptyList(), SOURCE, externalId)

    private fun withStages(id: String, externalId: String, vararg stages: SleepStage): SleepSession {
        val spans = stages.mapIndexed { index, stage ->
            SleepStageSpan(stage, 1_000L + index * 1_000, 2_000L + index * 1_000)
        }
        return night(id, externalId, 1_000, 9_000).copy(stages = spans)
    }

    private fun write(session: SleepSession, revision: Long?) =
        SleepImportWrite.Session(session, sourceRevision = revision, updatedAtMs = 100)

    private fun sourceDelete(externalId: String, revision: Long) =
        SleepImportWrite.SessionDeleted(SOURCE, externalId, revision, updatedAtMs = 60, deletedAtMs = 60)

    private companion object {
        val SOURCE = SourceId("health_connect")
    }
}
