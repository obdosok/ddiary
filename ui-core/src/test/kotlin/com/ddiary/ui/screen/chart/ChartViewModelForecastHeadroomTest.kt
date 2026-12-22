package com.ddiary.ui.screen.chart

import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.screen.composer.FakeInsulinRepository
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.settings.SettingsFakeRepository
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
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

/** The forecast headroom extends the chart's time axis past now (UI spec 0006, T10.70). */
@OptIn(ExperimentalCoroutinesApi::class)
class ChartViewModelForecastHeadroomTest {
    private val now = LocalDateTime.of(2026, 12, 20, 16, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun withoutAForecastTheWindowAndThePanRangeEndAtNow() = runChartTest {
        val (viewModel, _) = liveViewModel()

        viewModel.onPan(FIVE_HOURS_MS)
        val state = viewModel.state.value
        assertEquals(now, state.viewport?.endUtcMs)
        assertEquals(now, state.navigation.loadedRange?.toUtcMs)
        assertTrue(state.followingNow)
    }

    @Test
    fun theLiveWindowEndsThreeHoursAfterNowAndShowsTheWholeForecastAtTheDefaultSpan() = runChartTest {
        val (viewModel, _) = liveViewModel()

        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(THREE_HOURS_MS))

        val state = viewModel.state.value
        val viewport = checkNotNull(state.viewport)
        assertEquals(now + THREE_HOURS_MS, viewport.endUtcMs)
        assertEquals(ChartSpan.SIX_HOURS.millis, viewport.spanMillis)
        assertTrue(viewport.startUtcMs <= now, "the whole 3 h after now is inside the window")
        assertEquals(now + THREE_HOURS_MS, state.navigation.loadedRange?.toUtcMs)
        assertTrue(state.followingNow)
    }

    @Test
    fun panningStopsAtTheHeadroomAndNowReturnsToIt() = runChartTest {
        val (viewModel, _) = liveViewModel()
        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(THREE_HOURS_MS))

        viewModel.onPan(FIVE_HOURS_MS)
        assertEquals(now + THREE_HOURS_MS, viewModel.state.value.viewport?.endUtcMs)

        viewModel.onPan(-2 * HOUR_MS)
        assertEquals(now + HOUR_MS, viewModel.state.value.viewport?.endUtcMs)
        assertFalse(viewModel.state.value.followingNow)

        viewModel.onNow()
        assertEquals(now + THREE_HOURS_MS, viewModel.state.value.viewport?.endUtcMs)
        assertTrue(viewModel.state.value.followingNow)

        viewModel.selectSpan(ChartSpan.THREE_HOURS)
        assertEquals(now + THREE_HOURS_MS, viewModel.state.value.viewport?.endUtcMs)
    }

    @Test
    fun followingLiveAdvancesWithTimeAndTheHeadroom() = runChartTest {
        val (viewModel, repository, clock) = liveViewModel()
        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(THREE_HOURS_MS))

        val later = now + 10 * MINUTE_MS
        clock.epochMs = later
        repository.emit(listOf(reading("a", now - HOUR_MS), reading("b", later)))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(later + THREE_HOURS_MS, state.viewport?.endUtcMs)
        assertEquals(later + THREE_HOURS_MS, state.navigation.loadedRange?.toUtcMs)
        assertTrue(state.followingNow)
    }

    @Test
    fun losingTheForecastReturnsTheLiveWindowToNow() = runChartTest {
        val (viewModel, _) = liveViewModel()
        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(THREE_HOURS_MS))

        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(0L))

        val state = viewModel.state.value
        assertEquals(now, state.viewport?.endUtcMs)
        assertEquals(now, state.navigation.loadedRange?.toUtcMs)
        assertTrue(state.followingNow)
    }

    @Test
    fun withAFourHourForecastTheDefaultWindowIsThreeHoursBeforeNowToTheEndOfTheHeadroom() = runChartTest {
        val (viewModel, _) = liveViewModel()

        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(FOUR_HOURS_MS))

        val viewport = checkNotNull(viewModel.state.value.viewport)
        assertEquals(now + FOUR_HOURS_MS, viewport.endUtcMs)
        assertEquals(now - THREE_HOURS_MS, viewport.startUtcMs)
        assertTrue(viewModel.state.value.followingNow)

        viewModel.onPan(-HOUR_MS)
        viewModel.onNow()
        assertEquals(now - THREE_HOURS_MS, viewModel.state.value.viewport?.startUtcMs)
        assertEquals(now + FOUR_HOURS_MS, viewModel.state.value.viewport?.endUtcMs)
    }

    @Test
    fun losingTheForecastGoesBackToSixHoursEndingNow() = runChartTest {
        val (viewModel, _) = liveViewModel()
        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(FOUR_HOURS_MS))

        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(0L))

        val viewport = checkNotNull(viewModel.state.value.viewport)
        assertEquals(now, viewport.endUtcMs)
        assertEquals(ChartSpan.SIX_HOURS.millis, viewport.spanMillis)
    }

    @Test
    fun aHeadroomChangeKeepsAWindowTheUserZoomed() = runChartTest {
        val (viewModel, _) = liveViewModel()
        viewModel.onZoom(0.5, now)
        val zoomed = checkNotNull(viewModel.state.value.viewport).spanMillis

        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(FOUR_HOURS_MS))

        assertEquals(zoomed, viewModel.state.value.viewport?.spanMillis)
    }

    @Test
    fun aHeadroomChangeDoesNotMoveAWindowTheUserPanned() = runChartTest {
        val (viewModel, _) = liveViewModel()
        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(THREE_HOURS_MS))
        viewModel.onPan(-2 * HOUR_MS)
        val panned = checkNotNull(viewModel.state.value.viewport)

        viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(FOUR_HOURS_MS))

        assertEquals(panned, viewModel.state.value.viewport)
        assertFalse(viewModel.state.value.followingNow)
    }

    private data class Live(
        val viewModel: ChartViewModel,
        val repository: ChartFakeGlucoseRepository,
        val clock: FakeClock,
    )

    private fun TestScope.liveViewModel(): Live {
        val repository = ChartFakeGlucoseRepository().apply { emit(listOf(reading("a", now - HOUR_MS))) }
        val clock = FakeClock(now)
        val viewModel = ChartViewModel(
            ChartDependencies(
                observeChartWindow = ObserveChartWindowUseCase(
                    repository,
                    FakeInsulinRepository(),
                    ChartFakeMealRepository(),
                ),
                glucoseRepository = repository,
                observeDisplayUnit = ObserveDisplayUnitUseCase(SettingsFakeRepository()),
                observeActivityWindow = FakeChartActivityRepository().useCase(),
                idGenerator = FakeIdGenerator(),
                logger = FakeLogger(),
                clock = clock,
                localDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
            ),
        )
        advanceUntilIdle()
        return Live(viewModel, repository, clock)
    }

    private fun reading(id: String, utcEpochMs: Long): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(120.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 0),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun runChartTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
            advanceUntilIdle()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val THREE_HOURS_MS = 3 * HOUR_MS
        const val FOUR_HOURS_MS = 4 * HOUR_MS
        const val FIVE_HOURS_MS = 5 * HOUR_MS
    }
}
