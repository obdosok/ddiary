package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.InsulinImportWrite
import com.ddiary.diary.InsulinImportWriteResult
import com.ddiary.diary.InsulinRecord
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightInsulinImportTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val source = SourceId.LOCAL_COMPANION

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun importsActiveDoseWithProvenanceRevisionAndAirShotFlag() = runTest {
        val repository = repository()
        val record = TestRecord(id = "id-1", externalId = "ext-1", revision = 1, isAirShot = true).toRecord()

        val result = repository.importBatch(listOf(InsulinImportWrite.Active(record)))

        assertEquals(InsulinImportWriteResult(written = 1, ignored = 0), result)
        assertEquals(record, repository.observeDosesFrom(0).first().single())
        val row = database.insulinDoseQueries.selectAllForAudit().executeAsList().single()
        assertEquals("id-1", row.id)
        assertEquals("fiasp", row.insulin_id)
        assertEquals(1, row.is_air_shot)
        assertEquals("local_companion", row.source)
        assertEquals("ext-1", row.external_id)
        assertEquals(1, row.source_revision)
        assertNull(row.deleted_at_ms)
        assertNull(row.deleted_by)
        assertNull(row.injection_site)
        assertNull(row.injection_side)
    }

    @Test
    fun storesRawUnitsWithoutRounding() = runTest {
        val repository = repository()
        val rawUnits = 4.123456789

        repository.importBatch(
            listOf(
                InsulinImportWrite.Active(
                    TestRecord(id = "id-1", externalId = "ext-1", revision = 1, units = rawUnits).toRecord(),
                ),
            ),
        )

        assertEquals(rawUnits, repository.observeDosesFrom(0).first().single().dose.units)
        assertEquals(rawUnits, database.insulinDoseQueries.selectAllForAudit().executeAsList().single().dose_units)
    }

    @Test
    fun batchDedupKeepsOneRowForTheSameSourceAndExternalId() = runTest {
        val repository = repository()
        val first = TestRecord(id = "id-1", externalId = "ext-1", revision = 1).toRecord()
        val repeatInBatch = TestRecord(id = "id-2", externalId = "ext-1", revision = 1, units = 7.0).toRecord()
        val repeatAcrossBatches = TestRecord(id = "id-3", externalId = "ext-1", revision = 1, units = 8.0).toRecord()

        assertEquals(
            InsulinImportWriteResult(written = 1, ignored = 1),
            repository.importBatch(listOf(InsulinImportWrite.Active(first), InsulinImportWrite.Active(repeatInBatch))),
        )
        assertEquals(
            InsulinImportWriteResult(written = 0, ignored = 1),
            repository.importBatch(listOf(InsulinImportWrite.Active(repeatAcrossBatches))),
        )
        val stored = repository.observeDosesFrom(0).first().single()
        assertEquals("id-1", stored.id)
        assertEquals(4.5, stored.dose.units)
    }

    @Test
    fun higherRevisionUpdatesInPlaceWhileEqualAndLowerAreIgnored() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(InsulinImportWrite.Active(TestRecord(id = "id-1", externalId = "ext-1", revision = 1).toRecord())),
        )
        val second = TestRecord(
            id = "id-2",
            externalId = "ext-1",
            revision = 2,
            insulinId = "lantus",
            category = InsulinCategory.BASAL,
            units = 6.0,
            isAirShot = true,
        ).toRecord().copy(
            eventTime = EventTime(utcEpochMs = BASE_MS + 300_000, utcOffsetSeconds = -3_600),
            updatedAtMs = NOW_MS + 1_000,
        )

        val applied = repository.importBatch(listOf(InsulinImportWrite.Active(second)))
        assertEquals(InsulinImportWriteResult(written = 1, ignored = 0), applied)
        val updatedRow = repository.observeDosesFrom(0).first().single()
        assertEquals("id-1", updatedRow.id)
        assertEquals("lantus", updatedRow.insulinId)
        assertEquals(InsulinCategory.BASAL, updatedRow.category)
        assertEquals(6.0, updatedRow.dose.units)
        assertEquals(BASE_MS + 300_000, updatedRow.eventTime.utcEpochMs)
        assertEquals(-3_600, updatedRow.eventTime.utcOffsetSeconds)
        assertTrue(updatedRow.isAirShot)
        assertEquals(2, updatedRow.sourceRevision)
        assertEquals(NOW_MS + 1_000, updatedRow.updatedAtMs)

        val equal = TestRecord(id = "id-3", externalId = "ext-1", revision = 2, units = 1.0).toRecord()
        val lower = TestRecord(id = "id-4", externalId = "ext-1", revision = 1, units = 2.0).toRecord()
        assertEquals(
            InsulinImportWriteResult(written = 0, ignored = 2),
            repository.importBatch(listOf(InsulinImportWrite.Active(equal), InsulinImportWrite.Active(lower))),
        )
        assertEquals(updatedRow, repository.observeDosesFrom(0).first().single())
    }

    @Test
    fun revisionlessRepeatIsIgnored() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(InsulinImportWrite.Active(TestRecord(id = "id-1", externalId = "ext-1", revision = 1).toRecord())),
        )

        val result = repository.importBatch(
            listOf(
                InsulinImportWrite.Active(
                    TestRecord(id = "id-2", externalId = "ext-1", revision = null, units = 9.0).toRecord(),
                ),
            ),
        )

        assertEquals(InsulinImportWriteResult(written = 0, ignored = 1), result)
        assertEquals(4.5, repository.observeDosesFrom(0).first().single().dose.units)
    }

    @Test
    fun sourceDeletionSoftDeletesKeepsRevisionAndUsesSourceMarker() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(InsulinImportWrite.Active(TestRecord(id = "id-1", externalId = "ext-1", revision = 1).toRecord())),
        )

        val result = repository.importBatch(listOf(deletion(revision = 2, deletedAtMs = 5_000)))

        assertEquals(InsulinImportWriteResult(written = 1, ignored = 0), result)
        val raw = database.insulinDoseQueries.selectAllForAudit().executeAsList().single()
        assertEquals(5_000, raw.deleted_at_ms)
        assertEquals("source", raw.deleted_by)
        assertEquals(2, raw.source_revision)
        assertEquals(5_000, raw.updated_at_ms)
        assertTrue(repository.observeVisibleDoses().first().isEmpty())
        assertTrue(repository.observeDosesFrom(0).first().isEmpty())
        assertTrue(repository.observeDosesBetween(0, NOW_MS + 1).first().isEmpty())
        assertNull(repository.findActiveById("id-1"))
        assertEquals(
            InsulinImportWriteResult(written = 0, ignored = 1),
            repository.importBatch(listOf(deletion(revision = 2, deletedAtMs = 6_000))),
        )
    }

    @Test
    fun sourceDeletionOfAnUnknownRowIsIgnoredWithoutFabricatingADose() = runTest {
        val repository = repository()

        val result = repository.importBatch(listOf(deletion(externalId = "missing", revision = 2)))

        assertEquals(InsulinImportWriteResult(written = 0, ignored = 1), result)
        assertTrue(database.insulinDoseQueries.selectAllForAudit().executeAsList().isEmpty())
    }

    @Test
    fun higherRevisionOfASourceDeletedRowBringsItBack() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(InsulinImportWrite.Active(TestRecord(id = "id-1", externalId = "ext-1", revision = 1).toRecord())),
        )
        repository.importBatch(listOf(deletion(revision = 2, deletedAtMs = 5_000)))
        val correction = TestRecord(
            id = "id-2",
            externalId = "ext-1",
            revision = 3,
            insulinId = "humalog",
            units = 5.5,
        ).toRecord().copy(updatedAtMs = NOW_MS + 2_000)

        val result = repository.importBatch(listOf(InsulinImportWrite.Active(correction)))

        assertEquals(InsulinImportWriteResult(written = 1, ignored = 0), result)
        val raw = database.insulinDoseQueries.selectAllForAudit().executeAsList().single()
        assertEquals("id-1", raw.id)
        assertEquals("humalog", raw.insulin_id)
        assertEquals(5.5, raw.dose_units)
        assertEquals(3, raw.source_revision)
        assertNull(raw.deleted_at_ms)
        assertNull(raw.deleted_by)
        assertEquals(listOf("id-1"), repository.observeDosesFrom(0).first().map { it.id })
    }

    @Test
    fun userDeletedRowStaysDeletedAfterHigherRevisionImportAndOnlyRestoreBringsItBack() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(InsulinImportWrite.Active(TestRecord(id = "id-1", externalId = "ext-1", revision = 1).toRecord())),
        )
        assertTrue(repository.softDelete("id-1", 5_000))
        val reimport = TestRecord(
            id = "id-2",
            externalId = "ext-1",
            revision = 5,
            units = 9.0,
        ).toRecord().copy(updatedAtMs = NOW_MS + 5_000)

        val activeResult = repository.importBatch(listOf(InsulinImportWrite.Active(reimport)))
        val deleteResult = repository.importBatch(listOf(deletion(revision = 6, deletedAtMs = 7_000)))

        assertEquals(InsulinImportWriteResult(written = 0, ignored = 1), activeResult)
        assertEquals(InsulinImportWriteResult(written = 0, ignored = 1), deleteResult)
        val stillDeleted = database.insulinDoseQueries.selectAllForAudit().executeAsList().single()
        assertEquals(5_000, stillDeleted.deleted_at_ms)
        assertEquals("user", stillDeleted.deleted_by)
        assertEquals(1, stillDeleted.source_revision)
        assertEquals(4.5, stillDeleted.dose_units)
        assertTrue(repository.observeDosesFrom(0).first().isEmpty())

        assertTrue(repository.restore("id-1"))

        val restored = repository.observeDosesFrom(0).first().single()
        assertEquals("id-1", restored.id)
        assertEquals(4.5, restored.dose.units)
    }

    @Test
    fun batchRunsInOneTransactionAndRollsBackOnFailure() = runTest {
        val repository = repository()
        val first = TestRecord(id = "duplicate-id", externalId = "ext-1", revision = 1).toRecord()
        val conflictingId = TestRecord(id = "duplicate-id", externalId = "ext-2", revision = 1).toRecord()

        val failed = runCatching {
            repository.importBatch(
                listOf(InsulinImportWrite.Active(first), InsulinImportWrite.Active(conflictingId)),
            )
        }.isFailure

        assertTrue(failed)
        assertTrue(database.insulinDoseQueries.selectAllForAudit().executeAsList().isEmpty())
    }

    @Test
    fun importBatchRunsOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightInsulinRepository(database, dispatcher)

        repository.importBatch(
            listOf(InsulinImportWrite.Active(TestRecord(id = "id-1", externalId = "ext-1", revision = 1).toRecord())),
        )

        assertTrue(dispatcher.dispatchCount > 0)
        assertFalse(repository.observeDosesFrom(0).first().isEmpty())
    }

    private fun deletion(
        externalId: String = "ext-1",
        revision: Long? = 2,
        deletedAtMs: Long = 5_000,
    ): InsulinImportWrite.Deleted = InsulinImportWrite.Deleted(
        source = source,
        externalId = externalId,
        sourceRevision = revision,
        updatedAtMs = deletedAtMs,
        deletedAtMs = deletedAtMs,
    )

    private data class TestRecord(
        val id: String = "id-1",
        val externalId: String? = null,
        val revision: Long? = null,
        val insulinId: String = "fiasp",
        val category: InsulinCategory = InsulinCategory.BOLUS,
        val units: Double = 4.5,
        val isAirShot: Boolean = false,
    ) {
        fun toRecord(): InsulinRecord = InsulinRecord(
            id = id,
            insulinId = insulinId,
            category = category,
            dose = InsulinUnits(units),
            eventTime = EventTime(utcEpochMs = BASE_MS, utcOffsetSeconds = 7_200),
            injectionSite = null,
            injectionSide = null,
            isAirShot = isAirShot,
            source = SourceId.LOCAL_COMPANION,
            externalId = externalId,
            updatedAtMs = NOW_MS,
            sourceRevision = revision,
        )
    }

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }

    private fun TestScope.repository(): SqlDelightInsulinRepository =
        SqlDelightInsulinRepository(database, UnconfinedTestDispatcher(testScheduler))

    private companion object {
        const val BASE_MS = 1_700_000_000_000L
        const val NOW_MS = 1_700_000_001_000L
    }
}
