package com.ddiary.ui.full.analytics

import com.ddiary.ui.full.settings.FixedClock
import com.ddiary.ui.full.settings.RecordingLogger
import com.ddiary.ui.full.settings.SequentialIdGenerator
import kotlin.coroutines.cancellation.CancellationException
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
class DailyBalanceViewModelTest {
    private val port = FakeDailyBalancePort()
    private val logger = RecordingLogger()

    @Test
    fun itLoadsOnOpen() = runViewModelTest {
        val viewModel = viewModel()
        assertTrue(viewModel.state.value.loading)
        advanceUntilIdle()
        assertFalse(viewModel.state.value.loading)
        assertEquals(port.model, viewModel.state.value.model)
    }

    @Test
    fun aFailureIsLoggedOnceWithoutValuesAndRetryLoadsAgain() = runViewModelTest {
        port.failure = IllegalStateException("read 154 mg/dL")
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.error)
        assertFalse(viewModel.state.value.loading)
        val record = logger.records.single()
        assertEquals("ui.daily_balance_load_failed", record.eventCode.value)
        assertFalse(record.toString().contains("154"))

        port.failure = null
        viewModel.onRetry()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.error)
        assertEquals(port.model, viewModel.state.value.model)
        assertEquals(2, port.loads)
    }

    @Test
    fun cancellationIsNotAFailure() = runViewModelTest {
        port.failure = CancellationException("stop")
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(1, port.loads)
        assertFalse(viewModel.state.value.error)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun itRecomputesOnLaterResumesOnlyAndKeepsTheShownResultMeanwhile() = runViewModelTest {
        val viewModel = viewModel()
        viewModel.onResume()
        advanceUntilIdle()
        assertEquals(1, port.loads)

        viewModel.onResume()
        assertEquals(port.model, viewModel.state.value.model)
        advanceUntilIdle()
        assertEquals(2, port.loads)
    }

    @Test
    fun aSlowFirstLoadStaysLoadingWithoutAModel() = runViewModelTest {
        port.hang = true
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.loading)
        assertNull(viewModel.state.value.model)
    }

    private fun viewModel() = DailyBalanceViewModel(port, SequentialIdGenerator(), FixedClock(NOW_MS), logger)

    private fun runViewModelTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
