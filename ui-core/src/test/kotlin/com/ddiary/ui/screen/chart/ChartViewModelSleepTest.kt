package com.ddiary.ui.screen.chart

import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepSession
import com.ddiary.domain.sleep.SleepStage
import com.ddiary.domain.sleep.SleepStageSpan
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
class ChartViewModelSleepTest {
    private val now = LocalDateTime.of(2026, 12, 15, 8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun theLoadedRangesSleepReachesTheStateWithItsStages() = runChartTest {
        val stages = listOf(SleepStageSpan(SleepStage.DEEP, now - 5 * HOUR_MS, now - 4 * HOUR_MS))
        val sleep = FakeChartSleepRepository(listOf(night("n", now - 6 * HOUR_MS, now - 2 * HOUR_MS, stages)))
        val viewModel = createViewModel(sleep)
        advanceUntilIdle()

        val session = viewModel.state.value.sleep.sessions.single()
        assertEquals("n", session.id)
        assertEquals(stages, session.stages)
        assertEquals(SourceId.HEALTH_CONNECT, session.source)
    }

    @Test
    fun noSleepLeavesTheStateEmptySoTheStripIsAbsent() = runChartTest {
        val viewModel = createViewModel(FakeChartSleepRepository())
        advanceUntilIdle()

        assertTrue(viewModel.state.value.sleep.isEmpty)
    }

    @Test
    fun theAppsDefaultSleepSourceIsEmptyAndLeavesTheChartWorking() = runChartTest {
        val viewModel = createViewModel(sleep = null)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.sleep.isEmpty)
        assertTrue(!viewModel.state.value.loadError)
    }

    @Test
    fun sleepOlderThanTheLoadedRangeIsNotKept() = runChartTest {
        val oldStart = now - 5 * 24 * HOUR_MS
        val sleep = FakeChartSleepRepository(listOf(night("old", oldStart, oldStart + HOUR_MS)))
        val viewModel = createViewModel(sleep)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.sleep.isEmpty)
    }

    @Test
    fun theDefaultRangeKeepsAnOpenUpperBoundSoANewSessionArrives() = runChartTest {
        val sleep = FakeChartSleepRepository()
        val viewModel = createViewModel(sleep)
        advanceUntilIdle()
        assertEquals(Long.MAX_VALUE, sleep.requestedRanges.last().last)

        sleep.sessions.value = listOf(night("n", now - 3 * HOUR_MS, now - HOUR_MS))
        advanceUntilIdle()

        assertEquals(listOf("n"), viewModel.state.value.sleep.sessions.map { it.id })
    }

    @Test
    fun aSleepReadFailureLeavesTheChartWorkingAndLogsOnlyTheError() = runChartTest {
        val logger = FakeLogger()
        val viewModel = createViewModel(FakeChartSleepRepository(failure = IllegalStateException("db down")), logger)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.sleep.isEmpty)
        assertTrue(!state.loadError)
        val record = logger.records.single()
        assertEquals("ui.chart_sleep_load_failed", record.eventCode.value)
        assertEquals(now, record.utcEpochMs)
    }

    private fun createViewModel(sleep: FakeChartSleepRepository?, logger: FakeLogger = FakeLogger()): ChartViewModel {
        val repository = ChartFakeGlucoseRepository().apply { emit(emptyList()) }
        val base = ChartDependencies(
            observeChartWindow = ObserveChartWindowUseCase(
                repository,
                FakeInsulinRepository(),
                ChartFakeMealRepository(),
            ),
            glucoseRepository = repository,
            observeDisplayUnit = ObserveDisplayUnitUseCase(SettingsFakeRepository()),
            observeActivityWindow = FakeChartActivityRepository().useCase(),
            idGenerator = FakeIdGenerator(),
            logger = logger,
            clock = FakeClock(now),
            localDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
        )
        return ChartViewModel(if (sleep == null) base else base.copy(observeSleepWindow = sleep.useCase()))
    }

    private fun night(id: String, startUtcMs: Long, endUtcMs: Long, stages: List<SleepStageSpan> = emptyList()) =
        SleepSession(id, EventTime(startUtcMs, 0), endUtcMs, stages, SourceId.HEALTH_CONNECT, externalId = null)

    private fun runChartTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
    }
}
