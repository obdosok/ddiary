package com.ddiary.ui.full.home

import androidx.lifecycle.viewModelScope
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.RangeStatus
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TimeInRange
import com.ddiary.insights.TrendArrow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class LevelBHomeViewModelTest {
    @Test
    fun stateIsNullUntilAllFourFlowsEmit() = runViewModelTest {
        val range = MutableStateFlow(TargetRange.DEFAULT)
        val status = MutableStateFlow<RangeStatus?>(null)
        val trend = MutableStateFlow<GlucoseTrend?>(null)
        val timeInRange = MutableStateFlow<TimeInRange?>(null)
        val viewModel = LevelBHomeViewModel(
            observeTargetRange = { range },
            observeLatestRangeStatus = { status },
            observeGlucoseTrend = { trend },
            observeTimeInRange = { timeInRange.filterNotNull() },
        )
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.state.collect {}
        }
        runCurrent()

        assertNull(viewModel.state.value)

        val measured = TimeInRange.Measured(percent = 88, coverage = 0.8)
        timeInRange.value = measured
        advanceUntilIdle()

        assertEquals(
            LevelBHomeState(
                range = TargetRange.DEFAULT,
                status = null,
                trend = null,
                timeInRange = measured,
            ),
            viewModel.state.value,
        )
        job.cancel()
        viewModel.viewModelScope.cancel()
        advanceUntilIdle()
    }

    @Test
    fun combinesTheFourFlowsAndUpdatesWhenTheRangeChanges() = runViewModelTest {
        val range = MutableStateFlow(TargetRange.DEFAULT)
        val status = MutableStateFlow<RangeStatus?>(RangeStatus.BELOW)
        val trend = GlucoseTrend(delta5MgDl = 4.0, arrow = TrendArrow.RISING)
        val trendFlow = MutableStateFlow<GlucoseTrend?>(trend)
        val timeInRange = TimeInRange.Measured(percent = 88, coverage = 0.8)
        val timeInRangeFlow = MutableStateFlow(timeInRange)
        val viewModel = LevelBHomeViewModel(
            observeTargetRange = { range },
            observeLatestRangeStatus = { status },
            observeGlucoseTrend = { trendFlow },
            observeTimeInRange = { timeInRangeFlow },
        )
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.state.collect {}
        }
        advanceUntilIdle()

        assertEquals(
            LevelBHomeState(
                range = TargetRange.DEFAULT,
                status = RangeStatus.BELOW,
                trend = trend,
                timeInRange = timeInRange,
            ),
            viewModel.state.value,
        )

        val updated = TargetRange(
            low = GlucoseValue.fromMgDl(80.0),
            high = GlucoseValue.fromMgDl(160.0),
        )
        range.value = updated
        advanceUntilIdle()

        assertEquals(updated, viewModel.state.value?.range)
        assertEquals(RangeStatus.BELOW, viewModel.state.value?.status)
        job.cancel()
        viewModel.viewModelScope.cancel()
        advanceUntilIdle()
    }

    private fun runViewModelTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
