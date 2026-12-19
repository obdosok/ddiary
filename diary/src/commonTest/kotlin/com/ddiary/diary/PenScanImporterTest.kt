package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.insulin.PenDoseReading
import com.ddiary.domain.insulin.PenScan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

private const val FIASP = "fiasp"
private const val LANTUS = "lantus"

private fun catalogEntry(id: String, category: InsulinCategory) = InsulinCatalogEntry(
    id = id,
    name = id,
    category = category,
    onset = null,
    peak = null,
    totalDuration = null,
    isBuiltIn = true,
)

class PenScanImporterTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val repository = FakeInsulinRepository()
    private val penRegistry = FakePenRegistry()
    private val settings = FakeSettingsRepository()
    private val traceId = TraceId("trace-1")
    private val catalog = FixedInsulinCatalogRepository(
        listOf(
            catalogEntry(FIASP, InsulinCategory.BOLUS),
            catalogEntry(LANTUS, InsulinCategory.BASAL),
        ),
    )
    private val importer = importerWith(settings)
    private val now = clock.epochMs
    private val serial = "SERIAL-1234"

    private suspend fun rememberPen(insulinId: String = FIASP) {
        penRegistry.remember(RememberedPen(serial, "NovoPen 6", insulinId, lastReadUtcMs = 1L))
    }

    private fun importerWith(
        settingsRepository: SettingsRepository,
        insulinRepository: InsulinRepository = repository,
    ) = PenScanImporter(
        repository = insulinRepository,
        catalogRepository = catalog,
        penPorts = PenImportPorts(penRegistry, settingsRepository),
        clock = clock,
        idGenerator = SequentialIdGenerator(),
        logger = logger,
    )

    private fun reading(minutesAgo: Double, units: Double, relative: Long = (minutesAgo * 60).toLong()) =
        PenDoseReading(
            relativeSeconds = relative,
            units = InsulinUnits(units),
            eventTime = EventTime(now - (minutesAgo * 60_000).toLong(), 0),
        )

    private fun scan(vararg readings: PenDoseReading) = PenScan("NovoPen 6", serial, readings.toList())

    private suspend fun import(scan: PenScan, window: PenImportWindow? = null) =
        importer.importPenScan(scan, window, traceId)

    private suspend fun imported(scan: PenScan, window: PenImportWindow? = null) =
        assertIs<PenImportResult.Imported>(import(scan, window))

    private suspend fun companion(
        id: String,
        minutesAgo: Double,
        units: Double,
        category: InsulinCategory = InsulinCategory.BOLUS,
        isAirShot: Boolean = false,
    ) {
        repository.save(
            existing(
                category = category,
                doseUnits = units,
                utcEpochMs = now - (minutesAgo * 60_000).toLong(),
                source = SourceId.LOCAL_COMPANION,
                isAirShot = isAirShot,
            ).copy(id = id),
        )
    }

    private fun existing(
        category: InsulinCategory,
        doseUnits: Double,
        utcEpochMs: Long,
        source: SourceId,
        isAirShot: Boolean,
    ) = InsulinRecord(
        id = "existing-1",
        insulinId = if (category == InsulinCategory.BOLUS) FIASP else LANTUS,
        category = category,
        dose = InsulinUnits(doseUnits),
        eventTime = EventTime(utcEpochMs, 0),
        injectionSite = null,
        injectionSide = null,
        isAirShot = isAirShot,
        source = source,
        externalId = null,
        updatedAtMs = clock.epochMs,
    )

    @Test
    fun unknownPenReturnsNewPenWithoutWrites() = runTest {
        val result = import(scan(reading(10.0, 4.0), reading(5.0, 3.0)))

        assertEquals(PenImportResult.NewPen("NovoPen 6", serial, doseCount = 2), result)
        assertTrue(repository.importBatches.isEmpty())
        assertTrue(penRegistry.markReads.isEmpty())
    }

    @Test
    fun rememberedPenImportsWithTheDefaultSiteAndPenProvenance() = runTest {
        rememberPen()
        settings.setDefaultInjectionSite(InjectionSite.THIGH)

        val result = imported(scan(reading(10.0, 4.5, relative = 600)))

        val record = result.newRecords.single()
        assertEquals(SourceId.NFC_PEN, record.source)
        assertEquals("$serial:600:4.5", record.externalId)
        assertEquals(FIASP, record.insulinId)
        assertEquals(InsulinCategory.BOLUS, record.category)
        assertEquals(InjectionSite.THIGH, record.injectionSite)
        assertNull(record.injectionSide)
        assertFalse(record.isAirShot)
        assertEquals(now - 600_000L, record.eventTime.utcEpochMs)
        assertEquals(1, repository.importBatches.size)
    }

    @Test
    fun importsWithoutASiteWhenNoDefaultIsSet() = runTest {
        rememberPen()

        val result = imported(scan(reading(10.0, 4.0)))

        assertNull(result.newRecords.single().injectionSite)
    }

    @Test
    fun basalPenImportsAsBasalDoses() = runTest {
        rememberPen(LANTUS)

        val result = imported(scan(reading(10.0, 20.0)))

        assertEquals(InsulinCategory.BASAL, result.newRecords.single().category)
        assertEquals(LANTUS, result.newRecords.single().insulinId)
    }

    @Test
    fun flagsAirShotsWithTheStoredWindow() = runTest {
        rememberPen()
        val readings = arrayOf(reading(10.0, 2.0, relative = 1), reading(8.5, 6.0, relative = 2))

        assertEquals(listOf(true, false), imported(scan(*readings)).newRecords.map { it.isAirShot })

        val result = importerWith(FakeSettingsRepository(initialAirShotWindow = 1), FakeInsulinRepository())
            .importPenScan(scan(*readings), null, traceId)

        assertEquals(listOf(false, false), assertIs<PenImportResult.Imported>(result).newRecords.map { it.isAirShot })
    }

    @Test
    fun repeatScanWritesNothingAndCountsIgnored() = runTest {
        rememberPen()
        val readings = scan(reading(10.0, 4.0, relative = 1), reading(5.0, 3.0, relative = 2))
        imported(readings)

        val second = imported(readings)

        assertTrue(second.newRecords.isEmpty())
        assertEquals(2, second.ignored)
        assertEquals(2, repository.saved.size)
    }

    @Test
    fun userDeletedPenDoseStaysDeleted() = runTest {
        rememberPen()
        val readings = scan(reading(10.0, 4.0, relative = 1), reading(5.0, 3.0, relative = 2))
        val first = imported(readings)
        repository.softDelete(first.newRecords.first().id, now)

        val second = imported(readings)

        assertTrue(second.newRecords.isEmpty())
        assertEquals(2, second.ignored)
        assertEquals(listOf(first.newRecords[1].id), repository.observeVisibleDoses().first().map { it.id })
    }

    @Test
    fun skipsAReadingMatchingACompanionDoseWithinThreeMinutes() = runTest {
        rememberPen()
        companion("c-1", minutesAgo = 8.0, units = 4.0)

        val result = imported(scan(reading(10.0, 4.0)))

        assertEquals(1, result.alreadyInDiary.size)
        assertTrue(result.newRecords.isEmpty())
        assertTrue(repository.importBatches.isEmpty())
    }

    @Test
    fun listsTheMatchingDosesSourceAndReadingInTimeOrder() = runTest {
        rememberPen()
        companion("c-1", minutesAgo = 30.0, units = 2.0)
        companion("c-2", minutesAgo = 10.0, units = 4.0)

        val newestFirst = scan(reading(10.0, 4.0, relative = 1), reading(30.0, 2.0, relative = 2))
        val result = imported(newestFirst)

        assertEquals(
            listOf(
                PenAlreadyInDiary(newestFirst.readings[1].eventTime, InsulinUnits(2.0), SourceId.LOCAL_COMPANION),
                PenAlreadyInDiary(newestFirst.readings[0].eventTime, InsulinUnits(4.0), SourceId.LOCAL_COMPANION),
            ),
            result.alreadyInDiary,
        )
    }

    @Test
    fun companionDoseWithinToleranceAndExactlyThreeMinutesStillMatches() = runTest {
        rememberPen()
        companion("c-1", minutesAgo = 7.0, units = 4.05)

        val result = imported(scan(reading(10.0, 4.0)))

        assertEquals(1, result.alreadyInDiary.size)
    }

    @Test
    fun companionDoseFourMinutesAwayDoesNotMatch() = runTest {
        rememberPen()
        companion("c-1", minutesAgo = 6.0, units = 4.0)

        val result = imported(scan(reading(10.0, 4.0)))

        assertTrue(result.alreadyInDiary.isEmpty())
        assertEquals(1, result.newRecords.size)
    }

    @Test
    fun companionDoseOneTenthOfAUnitOffDoesNotMatch() = runTest {
        rememberPen()
        companion("c-1", minutesAgo = 8.0, units = 4.1)

        val result = imported(scan(reading(10.0, 4.0)))

        assertTrue(result.alreadyInDiary.isEmpty())
        assertEquals(1, result.newRecords.size)
    }

    @Test
    fun companionDoseOfAnotherCategoryDoesNotMatch() = runTest {
        rememberPen()
        companion("c-1", minutesAgo = 8.0, units = 4.0, category = InsulinCategory.BASAL)

        val result = imported(scan(reading(10.0, 4.0)))

        assertTrue(result.alreadyInDiary.isEmpty())
        assertEquals(1, result.newRecords.size)
    }

    @Test
    fun airShotCompanionDoseDoesNotMatch() = runTest {
        rememberPen()
        companion("c-1", minutesAgo = 8.0, units = 4.0, isAirShot = true)

        val result = imported(scan(reading(10.0, 4.0)))

        assertTrue(result.alreadyInDiary.isEmpty())
        assertEquals(1, result.newRecords.size)
    }

    @Test
    fun deletedCompanionDoseDoesNotMatch() = runTest {
        rememberPen()
        companion("c-1", minutesAgo = 8.0, units = 4.0)
        repository.softDelete("c-1", now)

        val result = imported(scan(reading(10.0, 4.0)))

        assertTrue(result.alreadyInDiary.isEmpty())
        assertEquals(1, result.newRecords.size)
    }

    @Test
    fun firstReadWindowOfSevenDaysSkipsOlderReadings() = runTest {
        rememberPen()
        val old = reading(8.0 * 24 * 60, 4.0, relative = 1)
        val recent = reading(6.0 * 24 * 60, 3.0, relative = 2)

        val result = imported(scan(old, recent), PenImportWindow.LAST_7_DAYS)

        assertEquals(1, result.skipped)
        assertEquals(listOf("$serial:2:3.0"), result.newRecords.map { it.externalId })
    }

    @Test
    fun allWindowAndLaterReadsKeepOldReadings() = runTest {
        rememberPen()
        val old = reading(8.0 * 24 * 60, 4.0, relative = 1)

        val all = imported(scan(old), PenImportWindow.ALL)
        val later = imported(scan(old, reading(5.0, 3.0, relative = 2)), window = null)

        assertEquals(1, all.newRecords.size)
        assertEquals(0, all.skipped)
        assertEquals(1, later.newRecords.size)
        assertEquals(1, later.ignored)
        assertEquals(0, later.skipped)
    }

    @Test
    fun skipsFutureAndInvalidReadings() = runTest {
        rememberPen()
        val future = reading(-5.0, 4.0, relative = 1)
        val zero = reading(5.0, 0.0, relative = 2)
        val valid = reading(10.0, 3.0, relative = 3)

        val result = imported(scan(future, zero, valid))

        assertEquals(2, result.skipped)
        assertEquals(listOf("$serial:3:3.0"), result.newRecords.map { it.externalId })
    }

    @Test
    fun updatesTheLastReadTimeAfterTheImport() = runTest {
        rememberPen()

        imported(scan(reading(10.0, 4.0)))
        imported(scan())

        assertEquals(listOf(serial to now, serial to now), penRegistry.markReads)
    }

    @Test
    fun undoImportDeletesExactlyTheNewRecords() = runTest {
        rememberPen()
        companion("c-1", minutesAgo = 8.0, units = 4.0)
        val result = imported(scan(reading(10.0, 4.0, relative = 1), reading(5.0, 3.0, relative = 2)))
        val undo = UndoPenImportUseCase(
            DeleteRecordUseCase(
                FakeGlucoseRepository(),
                repository,
                FakeMealRepository(),
                clock,
                logger,
            ),
        )

        undo(result.newRecords.map { it.id }, traceId)

        assertEquals(result.newRecords.map { it.id }, repository.softDeleteCalls.map { it.first })
        assertEquals(listOf("c-1"), repository.observeVisibleDoses().first().map { it.id })
        val again = imported(scan(reading(10.0, 4.0, relative = 1), reading(5.0, 3.0, relative = 2)))
        assertTrue(again.newRecords.isEmpty())
    }

    @Test
    fun storageFailureIsLoggedOnceWithoutHealthData() = runTest {
        rememberPen()
        val cause = IllegalStateException("disk full $serial 7.5")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> { import(scan(reading(10.0, 7.5))) }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.insulin_write_failed", record.eventCode.value)
        val rendered = record.toString()
        assertFalse(rendered.contains(serial), rendered)
        assertFalse(rendered.contains("7.5"), rendered)
        assertTrue(penRegistry.markReads.isEmpty())
    }

    @Test
    fun registryFailureIsLoggedOnce() = runTest {
        penRegistry.failure = IllegalStateException("registry down")

        assertFailsWith<DomainError.Storage> { import(scan(reading(10.0, 4.0))) }

        assertEquals(1, logger.records.size)
    }

    @Test
    fun cancellationIsRethrownUnlogged() = runTest {
        rememberPen()
        val cancellation = CancellationException("cancelled")
        repository.failure = cancellation

        val thrown = assertFailsWith<CancellationException> { import(scan(reading(10.0, 4.0))) }

        assertSame(cancellation, thrown)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun penWithAnUnknownInsulinIsRejected() = runTest {
        rememberPen("missing-insulin")

        val error = assertFailsWith<DomainError.Validation> { import(scan(reading(10.0, 4.0))) }

        assertEquals(DomainError.Field.INSULIN_ID, error.field)
        assertTrue(logger.records.isEmpty())
    }
}
