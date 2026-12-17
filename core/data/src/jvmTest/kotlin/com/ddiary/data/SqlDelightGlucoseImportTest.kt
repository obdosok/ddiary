package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.GlucoseImportWrite
import com.ddiary.diary.GlucoseImportWriteResult
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightGlucoseImportTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val source = SourceId.LOCAL_COMPANION

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun importsActiveReadingWithProvenanceRevisionAndChannel() = runTest {
        val repository = repository()
        val reading = reading(
            id = "id-1",
            externalId = "ext-1",
            revision = 1,
            channel = "libre_ble",
        )

        val result = repository.importBatch(listOf(GlucoseImportWrite.Active(reading)))

        assertEquals(GlucoseImportWriteResult(written = 1, ignored = 0), result)
        assertEquals(reading, repository.observeAuditReadings().first().single())
        val row = database.glucoseReadingQueries.selectAllForAudit().executeAsList().single()
        assertEquals("libre_ble", row.source_channel)
        assertEquals(1, row.source_revision)
        assertNull(row.deleted_at_ms)
        assertNull(row.deleted_by)
        assertEquals(listOf("id-1"), repository.observeReadings().first().map { it.id })
    }

    @Test
    fun storesRawMgDlWithoutRounding() = runTest {
        val repository = repository()
        val rawMgDl = 123.456789

        repository.importBatch(
            listOf(GlucoseImportWrite.Active(reading(id = "id-1", externalId = "ext-1", revision = 1, mgDl = rawMgDl))),
        )

        assertEquals(rawMgDl, repository.observeAuditReadings().first().single().value.mgDl)
        assertEquals(rawMgDl, database.glucoseReadingQueries.selectAllForAudit().executeAsList().single().mg_dl)
    }

    @Test
    fun batchDedupKeepsOneRowForTheSameSourceAndExternalId() = runTest {
        val repository = repository()
        val first = reading(id = "id-1", externalId = "ext-1", revision = 1)
        val repeatInBatch = reading(id = "id-2", externalId = "ext-1", revision = 1, mgDl = 180.0)
        val repeatAcrossBatches = reading(id = "id-3", externalId = "ext-1", revision = 1, mgDl = 200.0)

        assertEquals(
            GlucoseImportWriteResult(written = 1, ignored = 1),
            repository.importBatch(listOf(GlucoseImportWrite.Active(first), GlucoseImportWrite.Active(repeatInBatch))),
        )
        assertEquals(
            GlucoseImportWriteResult(written = 0, ignored = 1),
            repository.importBatch(listOf(GlucoseImportWrite.Active(repeatAcrossBatches))),
        )
        val stored = repository.observeAuditReadings().first().single()
        assertEquals("id-1", stored.id)
        assertEquals(126.0, stored.value.mgDl)
    }

    @Test
    fun higherRevisionUpdatesInPlaceWhileEqualAndLowerAreIgnored() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(GlucoseImportWrite.Active(reading(id = "id-1", externalId = "ext-1", revision = 1))),
        )
        val second = reading(
            id = "id-2",
            externalId = "ext-1",
            revision = 2,
            mgDl = 150.0,
            channel = "xdrip_sgv",
        ).copy(
            eventTime = EventTime(utcEpochMs = BASE_MS + 300_000, utcOffsetSeconds = -3_600),
            updatedAtMs = NOW_MS + 1_000,
        )

        val applied = repository.importBatch(listOf(GlucoseImportWrite.Active(second)))
        assertEquals(GlucoseImportWriteResult(written = 1, ignored = 0), applied)
        val updatedRow = repository.observeAuditReadings().first().single()
        assertEquals("id-1", updatedRow.id)
        assertEquals(150.0, updatedRow.value.mgDl)
        assertEquals(BASE_MS + 300_000, updatedRow.eventTime.utcEpochMs)
        assertEquals(-3_600, updatedRow.eventTime.utcOffsetSeconds)
        assertEquals("xdrip_sgv", updatedRow.sourceChannel)
        assertEquals(2, updatedRow.sourceRevision)
        assertEquals(NOW_MS + 1_000, updatedRow.updatedAtMs)

        val equal = reading(id = "id-3", externalId = "ext-1", revision = 2, mgDl = 90.0)
        val lower = reading(id = "id-4", externalId = "ext-1", revision = 1, mgDl = 80.0)
        assertEquals(
            GlucoseImportWriteResult(written = 0, ignored = 2),
            repository.importBatch(listOf(GlucoseImportWrite.Active(equal), GlucoseImportWrite.Active(lower))),
        )
        assertEquals(updatedRow, repository.observeAuditReadings().first().single())
    }

    @Test
    fun sourceDeletionSoftDeletesKeepsRevisionAndUsesSourceMarker() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(GlucoseImportWrite.Active(reading(id = "id-1", externalId = "ext-1", revision = 1))),
        )

        val result = repository.importBatch(listOf(deletion(revision = 2, deletedAtMs = 5_000)))

        assertEquals(GlucoseImportWriteResult(written = 1, ignored = 0), result)
        val row = repository.observeAuditReadings().first().single()
        assertEquals(5_000, row.updatedAtMs)
        val raw = database.glucoseReadingQueries.selectAllForAudit().executeAsList().single()
        assertEquals(5_000, raw.deleted_at_ms)
        assertEquals("source", raw.deleted_by)
        assertEquals(2, raw.source_revision)
        assertTrue(repository.observeReadings().first().isEmpty())
        assertTrue(repository.observeReadingsFrom(0).first().isEmpty())
        assertNull(repository.findActiveById("id-1"))
        assertEquals(
            GlucoseImportWriteResult(written = 0, ignored = 1),
            repository.importBatch(listOf(deletion(revision = 2, deletedAtMs = 6_000))),
        )
    }

    @Test
    fun sourceDeletionOfAnUnknownRowIsIgnoredWithoutFabricatingADose() = runTest {
        val repository = repository()

        val result = repository.importBatch(listOf(deletion(externalId = "missing", revision = 2)))

        assertEquals(GlucoseImportWriteResult(written = 0, ignored = 1), result)
        assertTrue(repository.observeAuditReadings().first().isEmpty())
    }

    @Test
    fun higherRevisionOfASourceDeletedRowBringsItBack() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(GlucoseImportWrite.Active(reading(id = "id-1", externalId = "ext-1", revision = 1))),
        )
        repository.importBatch(listOf(deletion(revision = 2, deletedAtMs = 5_000)))
        val correction = reading(
            id = "id-2",
            externalId = "ext-1",
            revision = 3,
            mgDl = 140.0,
            channel = "libre_nfc",
        ).copy(updatedAtMs = NOW_MS + 2_000)

        val result = repository.importBatch(listOf(GlucoseImportWrite.Active(correction)))

        assertEquals(GlucoseImportWriteResult(written = 1, ignored = 0), result)
        val raw = database.glucoseReadingQueries.selectAllForAudit().executeAsList().single()
        assertEquals("id-1", raw.id)
        assertEquals(140.0, raw.mg_dl)
        assertEquals(3, raw.source_revision)
        assertEquals("libre_nfc", raw.source_channel)
        assertNull(raw.deleted_at_ms)
        assertNull(raw.deleted_by)
        assertEquals(listOf("id-1"), repository.observeReadings().first().map { it.id })
    }

    @Test
    fun userDeletedRowStaysDeletedAfterHigherRevisionImportAndOnlyRestoreBringsItBack() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(GlucoseImportWrite.Active(reading(id = "id-1", externalId = "ext-1", revision = 1))),
        )
        assertTrue(repository.softDelete("id-1", 5_000))
        val reimport = reading(
            id = "id-2",
            externalId = "ext-1",
            revision = 5,
            mgDl = 180.0,
        ).copy(updatedAtMs = NOW_MS + 5_000)

        val activeResult = repository.importBatch(listOf(GlucoseImportWrite.Active(reimport)))
        val deleteResult = repository.importBatch(listOf(deletion(revision = 6, deletedAtMs = 7_000)))

        assertEquals(GlucoseImportWriteResult(written = 0, ignored = 1), activeResult)
        assertEquals(GlucoseImportWriteResult(written = 0, ignored = 1), deleteResult)
        val stillDeleted = database.glucoseReadingQueries.selectAllForAudit().executeAsList().single()
        assertEquals(5_000, stillDeleted.deleted_at_ms)
        assertEquals("user", stillDeleted.deleted_by)
        assertEquals(1, stillDeleted.source_revision)
        assertEquals(126.0, stillDeleted.mg_dl)
        assertTrue(repository.observeReadings().first().isEmpty())

        assertTrue(repository.restore("id-1"))

        val restored = repository.observeReadings().first().single()
        assertEquals("id-1", restored.id)
        assertEquals(126.0, restored.value.mgDl)
    }

    @Test
    fun implausibleIsKeptForAuditAndHiddenWhileOutOfRangeLoAndHiStayVisible() = runTest {
        val repository = repository()
        val imported = listOf(
            reading(id = "ok", externalId = "ext-ok", revision = 1, mgDl = 126.0),
            reading(
                id = "high",
                externalId = "ext-high",
                revision = 1,
                mgDl = 900.0,
            ).copy(status = GlucosePlausibilityStatus.IMPLAUSIBLE),
            reading(
                id = "low",
                externalId = "ext-low",
                revision = 1,
                mgDl = 10.0,
            ).copy(status = GlucosePlausibilityStatus.IMPLAUSIBLE),
        )
        repository.importBatch(imported.map { GlucoseImportWrite.Active(it) })
        insertRaw(id = "out-of-range", status = GlucosePlausibilityStatus.OUT_OF_RANGE, source = source.value)
        insertRaw(id = "lo", status = GlucosePlausibilityStatus.LO, source = source.value)
        insertRaw(id = "hi", status = GlucosePlausibilityStatus.HI, source = source.value)

        val auditIds = repository.observeAuditReadings().first().map { it.id }.toSet()
        val visibleIds = repository.observeReadings().first().map { it.id }.toSet()
        val visibleFromIds = repository.observeReadingsFrom(0).first().map { it.id }.toSet()
        val searchFilter = HistorySearchFilter(
            query = "g",
            matchGlucose = true,
            matchBolus = false,
            matchBasal = false,
            matchMeal = false,
            matchedSites = emptySet(),
        )
        val searchedIds = repository.observeSearchReadings(source, searchFilter).first().map { it.id }.toSet()

        assertEquals(setOf("ok", "high", "low", "out-of-range", "lo", "hi"), auditIds)
        val expectedVisible = setOf("ok", "out-of-range", "lo", "hi")
        assertEquals(expectedVisible, visibleIds)
        assertEquals(expectedVisible, visibleFromIds)
        assertEquals(expectedVisible, searchedIds)
    }

    @Test
    fun batchRunsInOneTransactionAndRollsBackOnFailure() = runTest {
        val repository = repository()
        val first = reading(id = "duplicate-id", externalId = "ext-1", revision = 1)
        val conflictingId = reading(id = "duplicate-id", externalId = "ext-2", revision = 1)

        val failed = runCatching {
            repository.importBatch(
                listOf(GlucoseImportWrite.Active(first), GlucoseImportWrite.Active(conflictingId)),
            )
        }.isFailure

        assertTrue(failed)
        assertTrue(repository.observeAuditReadings().first().isEmpty())
    }

    @Test
    fun importBatchRunsOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightGlucoseRepository(database, dispatcher)

        repository.importBatch(
            listOf(GlucoseImportWrite.Active(reading(id = "id-1", externalId = "ext-1", revision = 1))),
        )

        assertTrue(dispatcher.dispatchCount > 0)
    }

    private fun deletion(
        externalId: String = "ext-1",
        revision: Long? = 2,
        deletedAtMs: Long = 5_000,
    ): GlucoseImportWrite.Deleted = GlucoseImportWrite.Deleted(
        source = source,
        externalId = externalId,
        sourceRevision = revision,
        updatedAtMs = deletedAtMs,
        deletedAtMs = deletedAtMs,
    )

    private fun reading(
        id: String,
        externalId: String,
        revision: Long?,
        mgDl: Double = 126.0,
        channel: String? = "libre_ble",
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs = BASE_MS, utcOffsetSeconds = 7_200),
        source = source,
        externalId = externalId,
        updatedAtMs = NOW_MS,
        sourceRevision = revision,
        sourceChannel = channel,
    )

    private fun insertRaw(
        id: String,
        status: GlucosePlausibilityStatus,
        source: String,
        deletedAtMs: Long? = null,
    ) {
        database.glucoseReadingQueries.insert(
            id = id,
            timestamp_utc_ms = BASE_MS,
            utc_offset_sec = 7_200,
            mg_dl = 126.0,
            plausibility_status = status.name,
            source = source,
            external_id = null,
            source_revision = null,
            source_channel = null,
            source_delta_mg_dl = null,
            source_trend = null,
            updated_at_ms = NOW_MS,
            deleted_at_ms = deletedAtMs,
            deleted_by = null,
        )
    }

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }

    private fun TestScope.repository(): SqlDelightGlucoseRepository =
        SqlDelightGlucoseRepository(database, UnconfinedTestDispatcher(testScheduler))

    private companion object {
        const val BASE_MS = 1_700_000_000_000L
        const val NOW_MS = 1_700_000_001_000L
    }
}
