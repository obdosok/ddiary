package com.ddiary.ui.screen.chart

import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.activity.ActivityType
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.chart.ChartActivitySample
import com.ddiary.ui.chart.ChartPoint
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
class ChartViewModelActivityTest {
    private val now = epochMs(2026, 12, 15, 16, 0)

    @Test
    fun theLoadedRangesActivityReachesTheState() = runChartTest {
        val activity = FakeChartActivityRepository(
            samples = listOf(sample(ActivityMetric.HEART_RATE, now - HOUR_MS, 88.0)),
            sessions = listOf(manualSession("walk", now - 2 * HOUR_MS, now - HOUR_MS)),
        )
        val viewModel = createViewModel(activity)
        advanceUntilIdle()

        val state = viewModel.state.value.activity
        assertEquals(listOf(ChartActivitySample(ActivityMetric.HEART_RATE, now - HOUR_MS, 88.0)), state.samples)
        assertEquals(listOf("walk"), state.sessions.map { it.id })
        assertEquals(ActivityType.WALKING, state.sessions.single().type)
        assertTrue(state.sessions.single().isManual)
    }

    @Test
    fun noActivityLeavesTheStateEmptySoTheBandIsAbsent() = runChartTest {
        val viewModel = createViewModel(FakeChartActivityRepository())
        advanceUntilIdle()

        assertTrue(viewModel.state.value.activity.isEmpty)
    }

    @Test
    fun activityOlderThanTheLoadedRangeIsNotKept() = runChartTest {
        val activity = FakeChartActivityRepository(
            samples = listOf(sample(ActivityMetric.STEPS, now - 4 * 24 * HOUR_MS, 30.0)),
        )
        val viewModel = createViewModel(activity)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.activity.isEmpty)
    }

    @Test
    fun theDefaultRangeKeepsAnOpenUpperBoundSoNewMinutesArrive() = runChartTest {
        val activity = FakeChartActivityRepository()
        createViewModel(activity)
        advanceUntilIdle()

        assertEquals(Long.MAX_VALUE, activity.requestedRanges.last().last)
        assertEquals(now - 3 * 24 * HOUR_MS, activity.requestedRanges.last().first)
    }

    @Test
    fun aNewMinuteUpdatesTheBandWithoutReloadingTheGlucose() = runChartTest {
        val activity = FakeChartActivityRepository()
        val viewModel = createViewModel(activity)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.activity.isEmpty)

        activity.samples.value = listOf(sample(ActivityMetric.HEART_RATE, now - MINUTE_MS, 95.0))
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.activity.samples.size)
    }

    @Test
    fun aJumpedDayObservesThatDaysActivityOnly() = runChartTest {
        val day = LocalDate.of(2026, 12, 10)
        val dayNoon = epochMs(2026, 12, 10, 12, 0)
        val activity = FakeChartActivityRepository(
            samples = listOf(
                sample(ActivityMetric.HEART_RATE, dayNoon, 70.0),
                sample(ActivityMetric.HEART_RATE, now - HOUR_MS, 90.0),
            ),
        )
        val viewModel = createViewModel(activity)
        advanceUntilIdle()

        viewModel.onChartNavigation(ChartNavigationAction.DateSelected(day))
        advanceUntilIdle()

        val loaded = checkNotNull(viewModel.state.value.navigation.loadedRange)
        assertTrue(viewModel.state.value.navigation.customRange)
        assertEquals(listOf(dayNoon), viewModel.state.value.activity.samples.map { it.utcMs })
        assertEquals(loaded.toUtcMs - 1, activity.requestedRanges.last().last)
        assertEquals(loaded.fromUtcMs, activity.requestedRanges.last().first)
    }

    @Test
    fun anActivityReadFailureLeavesTheGlucoseChartWorkingAndLogsOnlyTheError() = runChartTest {
        val logger = FakeLogger()
        val failure = IllegalStateException("db down")
        val viewModel = createViewModel(
            FakeChartActivityRepository(failure = failure),
            logger = logger,
            glucose = listOf(reading("g", now - HOUR_MS, 110.0)),
        )
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("g"), state.points.map(ChartPoint::id))
        assertFalse(state.loadError)
        assertFalse(state.isLoading)
        assertTrue(state.activity.isEmpty)
        val record = logger.records.single()
        assertEquals("ui.chart_activity_load_failed", record.eventCode.value)
        assertEquals(now, record.utcEpochMs)
    }

    private fun createViewModel(
        activity: FakeChartActivityRepository,
        logger: FakeLogger = FakeLogger(),
        glucose: List<GlucoseReading> = emptyList(),
    ): ChartViewModel {
        val repository = ChartFakeGlucoseRepository().apply { emit(glucose) }
        return ChartViewModel(
            ChartDependencies(
                observeChartWindow = ObserveChartWindowUseCase(
                    repository,
                    FakeInsulinRepository(),
                    ChartFakeMealRepository(),
                ),
                glucoseRepository = repository,
                observeDisplayUnit = ObserveDisplayUnitUseCase(SettingsFakeRepository()),
                observeActivityWindow = activity.useCase(),
                idGenerator = FakeIdGenerator(),
                logger = logger,
                clock = FakeClock(now),
                localDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
            ),
        )
    }

    private fun sample(metric: ActivityMetric, utcMs: Long, value: Double) =
        ActivitySample(metric, EventTime(utcMs - utcMs % MINUTE_MS, 0), value, SourceId.HEALTH_CONNECT)

    private fun manualSession(id: String, startUtcMs: Long, endUtcMs: Long) = ActivitySession(
        id = id,
        start = EventTime(startUtcMs, 0),
        endUtcMs = endUtcMs,
        type = ActivityType.WALKING,
        intensity = null,
        note = null,
        source = SourceId.MANUAL,
        externalId = null,
    )

    private fun reading(id: String, utcEpochMs: Long, mgDl: Double) = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 0),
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
