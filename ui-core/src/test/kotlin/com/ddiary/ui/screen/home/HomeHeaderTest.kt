package com.ddiary.ui.screen.home

import com.ddiary.diary.BasalReminderUseCase
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.ObserveHomeUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.diary.InsulinRecord
import com.ddiary.ui.screen.composer.FakeInsulinCatalogRepository
import com.ddiary.ui.screen.composer.FakeInsulinRepository
import com.ddiary.ui.screen.history.HistoryFakeMealRepository
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class HomeHeaderTest {
    @Test
    fun mapperMarksFreshUpTo15MinutesStaleUpTo1HourAndNoDataBeyond() {
        val readAt = epochMs(2026, 12, 15, 10, 0)
        val display = homeDisplay()
        assertEquals(HomeHeaderFreshness.FRESH, mapped(readAt, 14).freshness)
        assertEquals(HomeAge.Minutes(14), mapped(readAt, 14).age)
        assertEquals(HomeHeaderFreshness.STALE, mapped(readAt, 16).freshness)
        assertEquals(HomeAge.Minutes(16), mapped(readAt, 16).age)
        assertEquals(HomeHeaderFreshness.STALE, mapped(readAt, 59).freshness)
        assertEquals(HomeAge.Minutes(59), mapped(readAt, 59).age)
        assertEquals(HomeHeaderFreshness.NO_DATA, mapped(readAt, 61).freshness)
        assertEquals(HomeAge.HoursMinutes(1, 1), mapped(readAt, 61).age)
        val at15 = mapHeaderReading(reading(readAt), readAt + 15 * MINUTE_MS, display)
        assertEquals(HomeHeaderFreshness.FRESH, at15.freshness)
        val at60 = mapHeaderReading(reading(readAt), readAt + 60 * MINUTE_MS, display)
        assertEquals(HomeHeaderFreshness.STALE, at60.freshness)
    }

    @Test
    fun mapperFormatsBothDisplayUnits() {
        val readAt = epochMs(2026, 12, 15, 10, 0)
        val mgDl = mapHeaderReading(reading(readAt, mgDl = 124.0), readAt, homeDisplay())
        assertEquals("124", mgDl.valueText)
        assertEquals("mg/dL", mgDl.unitText)
        val mmol = mapHeaderReading(
            reading(readAt, mgDl = 124.0),
            readAt,
            homeDisplay(unit = DisplayUnit.MMOL_L),
        )
        assertEquals("6.9", mmol.valueText)
        assertEquals("mmol/L", mmol.unitText)
    }

    @Test
    fun mapperMapsOnlyCompanionAndManualSourcesAndKeepsTheOutOfRangeMarker() {
        val readAt = epochMs(2026, 12, 15, 10, 0)
        val display = homeDisplay()
        assertEquals(
            HomeHeaderSource.COMPANION,
            mapHeaderReading(reading(readAt, source = SourceId.LOCAL_COMPANION), readAt, display).source,
        )
        val manual = mapHeaderReading(
            reading(readAt, source = SourceId.MANUAL, status = GlucosePlausibilityStatus.OUT_OF_RANGE),
            readAt,
            display,
        )
        assertEquals(HomeHeaderSource.FINGERSTICK, manual.source)
        assertTrue(manual.isOutOfRange)
        assertEquals(
            HomeHeaderSource.OTHER,
            mapHeaderReading(reading(readAt, source = SourceId.CGM_DIRECT), readAt, display).source,
        )
        assertEquals(
            HomeHeaderSource.OTHER,
            mapHeaderReading(reading(readAt, source = SourceId.NFC_PEN), readAt, display).source,
        )
        assertFalse(mapHeaderReading(reading(readAt), readAt, display).isOutOfRange)
    }

    @Test
    fun oldManualFingerstickStaysFreshWhileOldCompanionAndOtherAreNoData() = runHeaderTest {
        val now = epochMs(2026, 12, 15, 12, 0)
        val readAt = now - 2 * HOUR_MS
        val manualRepository = FakeGlucoseRepository().apply {
            emit(listOf(reading(readAt, source = SourceId.MANUAL)))
        }
        val manualViewModel = createViewModel(manualRepository, FakeClock(now))
        advanceUntilIdle()
        val manual = assertNotNull(manualViewModel.state.value.latestReading)
        assertEquals(HomeHeaderSource.FINGERSTICK, manual.source)
        assertEquals(HomeHeaderFreshness.FRESH, manual.freshness)
        assertEquals(HomeAge.Hours(2), manual.age)

        val companionRepository = FakeGlucoseRepository().apply {
            emit(listOf(reading(readAt, source = SourceId.LOCAL_COMPANION)))
        }
        val companionViewModel = createViewModel(companionRepository, FakeClock(now))
        advanceUntilIdle()
        val companion = assertNotNull(companionViewModel.state.value.latestReading)
        assertEquals(HomeHeaderSource.COMPANION, companion.source)
        assertEquals(HomeHeaderFreshness.NO_DATA, companion.freshness)
        assertEquals(HomeAge.Hours(2), companion.age)

        val otherRepository = FakeGlucoseRepository().apply {
            emit(listOf(reading(readAt, source = SourceId.CGM_DIRECT)))
        }
        val otherViewModel = createViewModel(otherRepository, FakeClock(now))
        advanceUntilIdle()
        val other = assertNotNull(otherViewModel.state.value.latestReading)
        assertEquals(HomeHeaderSource.OTHER, other.source)
        assertEquals(HomeHeaderFreshness.NO_DATA, other.freshness)
    }

    @Test
    fun mapperStatesAt14_16And61MinutesInMmolL() {
        val readAt = epochMs(2026, 12, 15, 10, 0)
        val display = homeDisplay(unit = DisplayUnit.MMOL_L)
        val at14 = mapHeaderReading(reading(readAt, mgDl = 124.0), readAt + 14 * MINUTE_MS, display)
        assertEquals("6.9", at14.valueText)
        assertEquals("mmol/L", at14.unitText)
        assertEquals(HomeHeaderFreshness.FRESH, at14.freshness)
        assertEquals(HomeAge.Minutes(14), at14.age)
        val at16 = mapHeaderReading(reading(readAt, mgDl = 124.0), readAt + 16 * MINUTE_MS, display)
        assertEquals("6.9", at16.valueText)
        assertEquals("mmol/L", at16.unitText)
        assertEquals(HomeHeaderFreshness.STALE, at16.freshness)
        assertEquals(HomeAge.Minutes(16), at16.age)
        val at61 = mapHeaderReading(reading(readAt, mgDl = 124.0), readAt + 61 * MINUTE_MS, display)
        assertEquals("6.9", at61.valueText)
        assertEquals("mmol/L", at61.unitText)
        assertEquals(HomeHeaderFreshness.NO_DATA, at61.freshness)
        assertEquals(HomeAge.HoursMinutes(1, 1), at61.age)
    }

    @Test
    fun sourceTrendIsPassedThroughOnlyWhenPresent() {
        val readAt = epochMs(2026, 12, 15, 10, 0)
        val display = homeDisplay()
        val trend = HeaderSourceTrend(arrowText = "\u2197", deltaText = "+0.4 mmol/L")
        val withTrend = mapHeaderReading(reading(readAt), readAt, display, sourceTrend = trend)
        assertEquals(trend, withTrend.sourceTrend)
        val withoutTrend = mapHeaderReading(reading(readAt), readAt, display)
        assertNull(withoutTrend.sourceTrend)
        val withSync = mapHeaderReading(
            reading(readAt),
            readAt + 2 * HOUR_MS,
            display,
            syncResult = HeaderSyncResult.NOT_RESPONDING,
        )
        assertEquals(HeaderSyncResult.NOT_RESPONDING, withSync.syncResult)
        assertNull(mapHeaderReading(reading(readAt), readAt, display).syncResult)
    }

    @Test
    fun stateHolderShowsCompanionReadingWithNoOptionalSyncOrTrend() = runHeaderTest {
        val now = epochMs(2026, 12, 15, 10, 0)
        val repository = FakeGlucoseRepository().apply {
            emit(listOf(reading(now - 3 * MINUTE_MS, source = SourceId.LOCAL_COMPANION)))
        }
        val viewModel = createViewModel(repository, FakeClock(now))
        advanceUntilIdle()
        val header = assertNotNull(viewModel.state.value.latestReading)
        assertEquals("124", header.valueText)
        assertEquals("mg/dL", header.unitText)
        assertEquals(HomeAge.Minutes(3), header.age)
        assertEquals(HomeHeaderSource.COMPANION, header.source)
        assertEquals(HomeHeaderFreshness.FRESH, header.freshness)
        assertNull(header.syncResult)
        assertNull(header.sourceTrend)
        assertFalse(header.isOutOfRange)
    }

    @Test
    fun newerFingerstickWinsOverCompanionAndCompanionWinsWhenNewest() = runHeaderTest {
        val now = epochMs(2026, 12, 15, 10, 0)
        val repository = FakeGlucoseRepository().apply {
            emit(
                listOf(
                    reading(now - 5 * MINUTE_MS, source = SourceId.LOCAL_COMPANION),
                    reading(now - 3 * MINUTE_MS, source = SourceId.MANUAL),
                ),
            )
        }
        val viewModel = createViewModel(repository, FakeClock(now))
        advanceUntilIdle()
        val manual = assertNotNull(viewModel.state.value.latestReading)
        assertEquals(HomeHeaderSource.FINGERSTICK, manual.source)
        assertEquals(HomeAge.Minutes(3), manual.age)

        repository.emit(
            listOf(
                reading(now - 3 * MINUTE_MS, source = SourceId.MANUAL),
                reading(now - MINUTE_MS, source = SourceId.LOCAL_COMPANION),
            ),
        )
        advanceUntilIdle()
        val companion = assertNotNull(viewModel.state.value.latestReading)
        assertEquals(HomeHeaderSource.COMPANION, companion.source)
        assertEquals(HomeAge.Minutes(1), companion.age)
    }

    @Test
    fun injectedMinuteTicksDriveAgeAndFreshnessFromTheClock() = runHeaderTest {
        val readAt = epochMs(2026, 12, 15, 10, 0)
        val clock = FakeClock(readAt + 14 * MINUTE_MS)
        val ticks = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val repository = FakeGlucoseRepository().apply {
            emit(listOf(reading(readAt, source = SourceId.LOCAL_COMPANION)))
        }
        val viewModel = createViewModel(repository, clock, ticks = ticks)
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect() }
        advanceUntilIdle()
        assertEquals(HomeHeaderFreshness.FRESH, assertNotNull(viewModel.state.value.latestReading).freshness)
        assertEquals(HomeAge.Minutes(14), assertNotNull(viewModel.state.value.latestReading).age)

        clock.epochMs = readAt + 16 * MINUTE_MS
        ticks.emit(Unit)
        advanceUntilIdle()
        assertEquals(HomeHeaderFreshness.STALE, assertNotNull(viewModel.state.value.latestReading).freshness)
        assertEquals(HomeAge.Minutes(16), assertNotNull(viewModel.state.value.latestReading).age)

        clock.epochMs = readAt + 59 * MINUTE_MS
        ticks.emit(Unit)
        advanceUntilIdle()
        assertEquals(HomeHeaderFreshness.STALE, assertNotNull(viewModel.state.value.latestReading).freshness)

        clock.epochMs = readAt + 61 * MINUTE_MS
        ticks.emit(Unit)
        advanceUntilIdle()
        assertEquals(HomeHeaderFreshness.NO_DATA, assertNotNull(viewModel.state.value.latestReading).freshness)
        assertEquals(HomeAge.HoursMinutes(1, 1), assertNotNull(viewModel.state.value.latestReading).age)
        collector.cancel()
        advanceUntilIdle()
    }

    @Test
    fun minuteTicksRunOnlyWhileAStateCollectorIsActive() = runHeaderTest {
        val readAt = epochMs(2026, 12, 15, 10, 0)
        val clock = FakeClock(readAt + 14 * MINUTE_MS)
        val ticks = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        var collectedTicks = 0
        val repository = FakeGlucoseRepository().apply {
            emit(listOf(reading(readAt, source = SourceId.LOCAL_COMPANION)))
        }
        val viewModel = createViewModel(
            repository,
            clock,
            ticks = ticks.onEach { collectedTicks += 1 },
        )
        advanceUntilIdle()
        assertEquals(HomeHeaderFreshness.FRESH, assertNotNull(viewModel.state.value.latestReading).freshness)

        clock.epochMs = readAt + 16 * MINUTE_MS
        ticks.emit(Unit)
        advanceUntilIdle()
        assertEquals(0, collectedTicks)
        assertEquals(HomeHeaderFreshness.FRESH, assertNotNull(viewModel.state.value.latestReading).freshness)

        val collector = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect() }
        advanceUntilIdle()
        ticks.emit(Unit)
        advanceUntilIdle()
        assertEquals(1, collectedTicks)
        assertEquals(HomeHeaderFreshness.STALE, assertNotNull(viewModel.state.value.latestReading).freshness)
        assertEquals(HomeAge.Minutes(16), assertNotNull(viewModel.state.value.latestReading).age)

        collector.cancel()
        advanceUntilIdle()
        clock.epochMs = readAt + 61 * MINUTE_MS
        ticks.emit(Unit)
        advanceUntilIdle()
        assertEquals(1, collectedTicks)
    }

    @Test
    fun stateHolderShowsNoReadingWhenThereIsNoGlucoseEvenWithInsulin() = runHeaderTest {
        val now = epochMs(2026, 12, 15, 10, 0)
        val insulin = FakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    InsulinRecord(
                        id = "dose",
                        insulinId = "fiasp",
                        category = InsulinCategory.BOLUS,
                        dose = InsulinUnits(4.0),
                        eventTime = EventTime(now - MINUTE_MS, 0),
                        injectionSite = null,
                        injectionSide = null,
                        isAirShot = false,
                        source = SourceId.MANUAL,
                        externalId = null,
                        updatedAtMs = now,
                    ),
                ),
            )
        }
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(now), insulin = insulin)
        advanceUntilIdle()
        assertNull(viewModel.state.value.latestReading)
    }

    @Test
    fun stateHolderFormatsHeaderInMmolL() = runHeaderTest {
        val now = epochMs(2026, 12, 15, 10, 0)
        val repository = FakeGlucoseRepository().apply {
            emit(listOf(reading(now - 2 * MINUTE_MS, mgDl = 124.0, source = SourceId.LOCAL_COMPANION)))
        }
        val viewModel = createViewModel(repository, FakeClock(now), unit = DisplayUnit.MMOL_L)
        advanceUntilIdle()
        val header = assertNotNull(viewModel.state.value.latestReading)
        assertEquals("6.9", header.valueText)
        assertEquals("mmol/L", header.unitText)
    }

    private fun mapped(readAt: Long, minutesLater: Int): HomeHeaderReading =
        mapHeaderReading(reading(readAt), readAt + minutesLater * MINUTE_MS, homeDisplay())

    private fun reading(
        utcEpochMs: Long,
        mgDl: Double = 124.0,
        source: SourceId = SourceId.LOCAL_COMPANION,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): GlucoseReading = GlucoseReading(
        id = "reading-$utcEpochMs-$source",
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 0),
        source = source,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun createViewModel(
        repository: FakeGlucoseRepository,
        clock: FakeClock,
        insulin: FakeInsulinRepository = FakeInsulinRepository(),
        unit: DisplayUnit = DisplayUnit.MG_DL,
        ticks: Flow<Unit> = emptyFlow(),
    ): HomeViewModel = HomeViewModel(
        dependencies = HomeDependencies(
            observeHome = ObserveHomeUseCase(repository, insulin, HistoryFakeMealRepository(), clock),
            basalReminder = BasalReminderUseCase(
                FakeBasalScheduleRepository(),
                insulin,
                clock,
                FixedOffsetResolver,
            ),
            observeInsulinCatalog = ObserveInsulinCatalogUseCase(
                FakeInsulinCatalogRepository(homeCatalogEntries()),
            ),
            idGenerator = FakeIdGenerator(),
            logger = FakeLogger(),
            clock = clock,
            localDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
        ),
        time = ManualGlucoseTime(clock, DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC)),
        display = homeDisplay(unit = unit),
        minuteTicks = ticks,
    )

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun runHeaderTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
    }
}
