package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.InsulinRecord
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightInsulinRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun savesAndReadsBackAllFields() = runTest {
        val repository = repository()
        val expected = record(
            insulinId = "lantus",
            category = InsulinCategory.BASAL,
            doseUnits = 4.5,
            source = SourceId.NFC_PEN,
            externalId = "ext-1",
            injectionSite = InjectionSite.ABDOMEN,
            injectionSide = InjectionSide.LEFT,
            isAirShot = true,
        )

        repository.save(expected)

        val row = database.insulinDoseQueries.selectAllForAudit().executeAsList().single()
        assertEquals("id-1", row.id)
        assertEquals("lantus", row.insulin_id)
        assertEquals(4.5, row.dose_units)
        assertEquals(BASE_MS, row.timestamp_utc_ms)
        assertEquals(7200, row.utc_offset_sec)
        assertEquals("abdomen", row.injection_site)
        assertEquals("LEFT", row.injection_side)
        assertEquals(1, row.is_air_shot)
        assertEquals("nfc", row.source)
        assertEquals("ext-1", row.external_id)
        assertNull(row.source_revision)
        assertEquals(1_700_000_001_000, row.updated_at_ms)
        assertNull(row.deleted_at_ms)

        val found = repository.findDuplicateInWindow(
            category = InsulinCategory.BASAL,
            dose = InsulinUnits(4.5),
            fromUtcEpochMs = BASE_MS,
            toUtcEpochMs = BASE_MS,
            anchorUtcEpochMs = BASE_MS,
        )
        assertEquals(expected, found)
    }

    @Test
    fun duplicateQueryIncludesBothEdgesAndExcludesOutside() = runTest {
        val repository = repository()
        repository.save(record(id = "id-1"))

        assertEquals("id-1", find(repository, from = BASE_MS, to = BASE_MS)?.id)
        assertNull(find(repository, from = BASE_MS + 1, to = BASE_MS + 1_000))
        assertNull(find(repository, from = BASE_MS - 1_000, to = BASE_MS - 1))
    }

    @Test
    fun duplicateQueryMatchesSameCategoryAndDoseOnly() = runTest {
        val repository = repository()
        repository.save(record(id = "bolus-4", doseUnits = 4.0))
        repository.save(record(id = "basal-4", insulinId = "lantus", category = InsulinCategory.BASAL, doseUnits = 4.0))
        repository.save(record(id = "bolus-4.5", doseUnits = 4.5))

        assertEquals("bolus-4", find(repository, InsulinCategory.BOLUS, 4.0)?.id)
        assertEquals("basal-4", find(repository, InsulinCategory.BASAL, 4.0)?.id)
        assertEquals("bolus-4.5", find(repository, InsulinCategory.BOLUS, 4.5)?.id)
        assertNull(find(repository, InsulinCategory.BOLUS, 5.0))
    }

    @Test
    fun duplicateQueryOnlyConsidersManualAndNfcAndPicksNearest() = runTest {
        val repository = repository()
        repository.save(record(id = "imported", source = SourceId.LOCAL_COMPANION))
        assertNull(find(repository))

        repository.save(record(id = "manual", utcEpochMs = BASE_MS - 10 * MINUTE_MS))
        repository.save(record(id = "nfc", source = SourceId.NFC_PEN, externalId = "ext-1", utcEpochMs = BASE_MS + 5 * MINUTE_MS))

        assertEquals("nfc", find(repository, anchor = BASE_MS)?.id)
        assertEquals("manual", find(repository, anchor = BASE_MS - 20 * MINUTE_MS)?.id)
    }

    @Test
    fun duplicateQueryExcludesSoftDeletedButKeepsAirShots() = runTest {
        val repository = repository()
        database.insulinDoseQueries.insert(
            id = "deleted", insulin_id = "fiasp", dose_units = 4.0, timestamp_utc_ms = BASE_MS,
            utc_offset_sec = 7200, injection_site = null, injection_side = null, is_air_shot = 0,
            source = "manual", external_id = null, source_revision = null,
            updated_at_ms = BASE_MS + 1_000, deleted_at_ms = BASE_MS + 1_000,
        )
        assertNull(find(repository))

        repository.save(record(id = "air-shot", isAirShot = true))

        assertEquals("air-shot", find(repository)?.id)
    }

    @Test
    fun saveAndDuplicateQueryRunOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightInsulinRepository(database, dispatcher)

        repository.save(record(id = "id-1"))
        val dispatchesAfterSave = dispatcher.dispatchCount
        find(repository)

        assertTrue(dispatchesAfterSave > 0, "save() must run on the injected I/O dispatcher")
        assertTrue(dispatcher.dispatchCount > dispatchesAfterSave, "findDuplicateInWindow() must use it too")
    }

    private suspend fun find(
        repository: SqlDelightInsulinRepository,
        category: InsulinCategory = InsulinCategory.BOLUS,
        doseUnits: Double = 4.0,
        from: Long = BASE_MS - 45 * MINUTE_MS,
        to: Long = BASE_MS + 45 * MINUTE_MS,
        anchor: Long = BASE_MS,
    ): InsulinRecord? = repository.findDuplicateInWindow(
        category = category,
        dose = InsulinUnits(doseUnits),
        fromUtcEpochMs = from,
        toUtcEpochMs = to,
        anchorUtcEpochMs = anchor,
    )

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }

    private fun TestScope.repository(): SqlDelightInsulinRepository =
        SqlDelightInsulinRepository(database, UnconfinedTestDispatcher(testScheduler))

    private fun record(
        id: String = "id-1",
        insulinId: String = "fiasp",
        category: InsulinCategory = InsulinCategory.BOLUS,
        doseUnits: Double = 4.0,
        utcEpochMs: Long = BASE_MS,
        source: SourceId = SourceId.MANUAL,
        externalId: String? = null,
        injectionSite: InjectionSite? = null,
        injectionSide: InjectionSide? = null,
        isAirShot: Boolean = false,
    ) = InsulinRecord(
        id = id,
        insulinId = insulinId,
        category = category,
        dose = InsulinUnits(doseUnits),
        eventTime = EventTime(utcEpochMs, 7200),
        injectionSite = injectionSite,
        injectionSide = injectionSide,
        isAirShot = isAirShot,
        source = source,
        externalId = externalId,
        updatedAtMs = 1_700_000_001_000,
    )

    private companion object {
        const val BASE_MS = 1_700_000_000_000L
        const val MINUTE_MS = 60_000L
    }
}
