package com.ddiary.ui.full.analytics

import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.Sufficiency
import com.ddiary.ui.full.settings.FixedClock
import com.ddiary.ui.full.settings.RecordingLogger
import com.ddiary.ui.full.settings.SequentialIdGenerator
import java.util.concurrent.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
class AnalyticsViewModelTest {
    @Test
    fun firstOpenIsLoadingUntilTheFirstResult() = runViewModelTest {
        val source = FakeAnalyticsSource()
        val viewModel = viewModel(source)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.loading)
        assertNull(viewModel.state.value.metrics)

        source.metricsFlow.emit(metrics())
        advanceUntilIdle()
        assertFalse(viewModel.state.value.loading)
        assertEquals(AnalyticsPeriod.DAYS_14, viewModel.state.value.selectedPeriod)
    }

    @Test
    fun aChipTapSavesThePeriodAndKeepsThePreviousResultLoadingUntilTheNewOne() = runViewModelTest {
        val source = FakeAnalyticsSource()
        val viewModel = viewModel(source)
        source.metricsFlow.emit(metrics())
        advanceUntilIdle()

        viewModel.onPeriodSelected(AnalyticsPeriod.DAYS_30)
        advanceUntilIdle()
        assertEquals(listOf(AnalyticsPeriod.DAYS_30), source.selected)
        assertEquals(AnalyticsPeriod.DAYS_30, viewModel.state.value.selectedPeriod)
        assertTrue(viewModel.state.value.loading)
        assertEquals(AnalyticsPeriod.DAYS_14, viewModel.state.value.metrics?.period)

        source.metricsFlow.emit(metrics(period = AnalyticsPeriod.DAYS_30))
        advanceUntilIdle()
        assertFalse(viewModel.state.value.loading)
        assertEquals(AnalyticsPeriod.DAYS_30, viewModel.state.value.metrics?.period)
    }

    @Test
    fun tappingTheSelectedChipDoesNotSaveAgain() = runViewModelTest {
        val source = FakeAnalyticsSource()
        val viewModel = viewModel(source)
        source.metricsFlow.emit(metrics())
        advanceUntilIdle()

        viewModel.onPeriodSelected(AnalyticsPeriod.DAYS_14)
        advanceUntilIdle()
        assertTrue(source.selected.isEmpty())
    }

    @Test
    fun aFailingSaveIsLoggedOnceAndTheChipsStayUsable() = runViewModelTest {
        val source = FakeAnalyticsSource().apply { selectFailure = IllegalStateException("disk 154 mg/dL") }
        val logger = RecordingLogger()
        val viewModel = viewModel(source, logger)
        source.metricsFlow.emit(metrics())
        advanceUntilIdle()

        viewModel.onPeriodSelected(AnalyticsPeriod.DAYS_7)
        advanceUntilIdle()

        assertEquals(1, logger.records.size)
        assertEquals("ui.analytics_period_save_failed", logger.records.single().eventCode.value)
        assertEquals(AnalyticsPeriod.DAYS_14, viewModel.state.value.selectedPeriod)
        assertFalse(viewModel.state.value.loading)

        source.selectFailure = null
        viewModel.onPeriodSelected(AnalyticsPeriod.DAYS_7)
        advanceUntilIdle()
        assertEquals(listOf(AnalyticsPeriod.DAYS_7, AnalyticsPeriod.DAYS_7), source.selected)
        assertEquals(AnalyticsPeriod.DAYS_7, viewModel.state.value.selectedPeriod)
    }

    @Test
    fun aResultForANewTargetRangeReplacesTheShownOne() = runViewModelTest {
        val source = FakeAnalyticsSource()
        val viewModel = viewModel(source)
        source.metricsFlow.emit(metrics(targetRange = range(70.0, 180.0)))
        advanceUntilIdle()
        source.metricsFlow.emit(metrics(targetRange = range(80.0, 160.0)))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.loading)
        assertEquals(range(80.0, 160.0), viewModel.state.value.metrics?.targetRange)
    }

    @Test
    fun retryAfterAFailureCollectsAgainOnceAndClearsTheBanner() = runViewModelTest {
        val source = FakeAnalyticsSource().apply { metricsFailure = IllegalStateException("read 154 mg/dL") }
        val logger = RecordingLogger()
        val viewModel = viewModel(source, logger)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.error)
        assertFalse(viewModel.state.value.loading)
        assertEquals(1, logger.records.size)
        val record = logger.records.single()
        assertEquals("ui.analytics_load_failed", record.eventCode.value)
        assertFalse(record.toString().contains("154"))
        assertFalse(record.error.toString().contains("154"))

        source.metricsFailure = null
        viewModel.onRetry()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.error)
        assertEquals(2, source.metricsCollections)
        assertTrue(viewModel.state.value.loading)

        source.metricsFlow.emit(metrics())
        advanceUntilIdle()
        assertEquals(AnalyticsPeriod.DAYS_14, viewModel.state.value.metrics?.period)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun aFailureAfterAResultKeepsThatResultVisibleWithTheBanner() = runViewModelTest {
        val source = FakeAnalyticsSource().apply { failureAfterResult = IllegalStateException("x") }
        val logger = RecordingLogger()
        val viewModel = viewModel(source, logger)
        source.metricsFlow.emit(metrics())
        advanceUntilIdle()

        assertTrue(viewModel.state.value.error)
        assertFalse(viewModel.state.value.loading)
        assertEquals(AnalyticsPeriod.DAYS_14, viewModel.state.value.metrics?.period)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun cancellationIsNotAFailure() = runViewModelTest {
        val source = FakeAnalyticsSource().apply { metricsFailure = CancellationException("stop") }
        val logger = RecordingLogger()
        val viewModel = viewModel(source, logger)
        advanceUntilIdle()

        assertTrue(logger.records.isEmpty())
        assertFalse(viewModel.state.value.error)
    }

    @Test
    fun theFirstResumeDoesNotRefreshAndLaterOnesDo() = runViewModelTest {
        val source = FakeAnalyticsSource()
        val viewModel = viewModel(source)
        viewModel.onResume()
        assertEquals(0, source.refreshes)
        viewModel.onResume()
        assertEquals(1, source.refreshes)
    }

    private fun viewModel(source: FakeAnalyticsSource, logger: RecordingLogger = RecordingLogger()) =
        AnalyticsViewModel(source, SequentialIdGenerator(), FixedClock(NOW_MS), logger)

    private fun runViewModelTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
