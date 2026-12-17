package com.ddiary.ui.screen.chart

import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.screen.composer.FakeInsulinRepository
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.settings.SettingsFakeRepository
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ChartViewModelNavigationTest {
    @Test
    fun jumpingFromACustomOlderDayBackToTodayLoadsToday() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val old = reading("old", epochMs(2026, 12, 10, 12, 0), 100.0)
        val today = reading("today", now - HOUR_MS, 140.0)
        val repository = ChartFakeGlucoseRepository().apply { emit(listOf(old, today)) }
        val viewModel = createViewModel(repository, clock = FakeClock(now))
        advanceUntilIdle()

        viewModel.onChartNavigation(ChartNavigationAction.DateSelected(LocalDate.of(2026, 12, 10)))
        advanceUntilIdle()
        assertEquals(listOf(ChartPoint.from(old)), viewModel.state.value.points)
        assertTrue(viewModel.state.value.navigation.customRange)

        viewModel.onChartNavigation(ChartNavigationAction.DateSelected(LocalDate.of(2026, 12, 15)))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf(ChartPoint.from(today)), state.points)
        assertEquals(chartDayViewport(LocalDate.of(2026, 12, 15)), state.viewport)
        assertEquals(chartDayLoadedRange(LocalDate.of(2026, 12, 15)), state.navigation.loadedRange)
        assertEquals(ChartSpan.TWENTY_FOUR_HOURS, state.span)
        assertTrue(state.navigation.customRange)
    }

    @Test
    fun focusingOutsideTheCustomLoadedRangeLoadsThatDay() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val old = reading("old", epochMs(2026, 12, 10, 12, 0), 100.0)
        val today = reading("today", now - HOUR_MS, 140.0)
        val repository = ChartFakeGlucoseRepository().apply { emit(listOf(old, today)) }
        val viewModel = createViewModel(repository, clock = FakeClock(now))
        advanceUntilIdle()
        viewModel.onChartNavigation(ChartNavigationAction.DateSelected(LocalDate.of(2026, 12, 10)))
        advanceUntilIdle()

        val focusTime = today.eventTime.utcEpochMs
        viewModel.onChartNavigation(
            ChartNavigationAction.FocusTime(focusTime, today.eventTime.utcOffsetSeconds),
        )
        advanceUntilIdle()

        val state = viewModel.state.value
        val todayRange = chartDayLoadedRange(LocalDate.of(2026, 12, 15))
        assertEquals(listOf(ChartPoint.from(today)), state.points)
        assertEquals(todayRange, state.navigation.loadedRange)
        assertEquals(
            ChartViewport.centredOn(focusTime, ChartSpan.TWENTY_FOUR_HOURS.millis, todayRange),
            state.viewport,
        )
        assertFalse(state.followingNow)
    }

    @Test
    fun initialLoadAndChipChangeDoNotMarkTheStateAsDayLoading() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val live = reading("live", now - HOUR_MS, 100.0)
        val repository = ChartFakeGlucoseRepository().apply { emit(listOf(live)) }
        val viewModel = createViewModel(repository, clock = FakeClock(now))
        assertTrue(viewModel.state.value.isLoading)
        assertFalse(viewModel.state.value.isLoadingDay)
        advanceUntilIdle()

        viewModel.selectSpan(ChartSpan.THREE_HOURS)
        assertTrue(viewModel.state.value.isLoading)
        assertFalse(viewModel.state.value.isLoadingDay)
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun aLiveEmissionAfterAFailedOlderDayLoadKeepsTheErrorAndTheWindowUntilRetry() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val live = reading("live", now - HOUR_MS, 100.0)
        val repository = ChartFakeGlucoseRepository().apply { emit(listOf(live)) }
        val logger = FakeLogger()
        val viewModel = createViewModel(
            repository,
            clock = FakeClock(now),
            deps = ChartTestDeps(logger = logger),
        )
        advanceUntilIdle()
        val oldViewport = viewModel.state.value.viewport
        val oldPoints = viewModel.state.value.points

        repository.windowFailure = DomainError.Storage(IllegalStateException("old day broken"))
        viewModel.onChartNavigation(ChartNavigationAction.DateSelected(LocalDate.of(2026, 12, 10)))
        advanceUntilIdle()
        assertTrue(viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.isLoading)

        repository.windowFailure = null
        val newer = reading("newer", now - 30 * MINUTE_MS, 110.0)
        repository.emit(listOf(live, newer))
        advanceUntilIdle()

        val failed = viewModel.state.value
        assertTrue(failed.loadError)
        assertFalse(failed.isLoading)
        assertEquals(oldViewport, failed.viewport)
        assertEquals(oldPoints, failed.points)

        val loaded = reading("old", epochMs(2026, 12, 10, 12, 0), 124.0)
        repository.emit(listOf(live, newer, loaded))
        viewModel.onRetryLoad()
        advanceUntilIdle()

        val retried = viewModel.state.value
        assertFalse(retried.loadError)
        assertFalse(retried.isLoading)
        assertEquals(chartDayViewport(LocalDate.of(2026, 12, 10)), retried.viewport)
        assertEquals(listOf(ChartPoint.from(loaded)), retried.points)
        assertEquals(1, logger.records.size)
    }

    private fun chartDayViewport(date: LocalDate): ChartViewport =
        ChartViewport.day(
            dayStartUtcMs = startOfDayUtcMs(date),
            dayEndUtcMs = startOfDayUtcMs(date.plusDays(1)),
        )

    private fun chartDayLoadedRange(date: LocalDate): ChartLoadedRange =
        ChartLoadedRange(
            fromUtcMs = startOfDayUtcMs(date.minusDays(1)),
            toUtcMs = startOfDayUtcMs(date.plusDays(2)),
        )

    private fun startOfDayUtcMs(date: LocalDate): Long =
        date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

    private data class ChartTestDeps(
        val settings: SettingsFakeRepository = SettingsFakeRepository(),
        val logger: FakeLogger = FakeLogger(),
        val idGenerator: FakeIdGenerator = FakeIdGenerator(),
        val insulin: FakeInsulinRepository = FakeInsulinRepository(),
        val meals: ChartFakeMealRepository = ChartFakeMealRepository(),
    )

    private fun createViewModel(
        repository: ChartFakeGlucoseRepository,
        clock: FakeClock,
        deps: ChartTestDeps = ChartTestDeps(),
    ): ChartViewModel = ChartViewModel(
        ChartDependencies(
            observeChartWindow = ObserveChartWindowUseCase(repository, deps.insulin, deps.meals),
            observeReadings = ObserveGlucoseReadingsUseCase(repository),
            observeDisplayUnit = ObserveDisplayUnitUseCase(deps.settings),
            idGenerator = deps.idGenerator,
            logger = deps.logger,
            clock = clock,
            localDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
        ),
    )

    private fun reading(
        id: String,
        utcEpochMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 3_600),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun runChartTest(block: suspend TestScope.() -> Unit) = runTest {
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
