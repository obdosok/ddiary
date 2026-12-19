package com.ddiary.ui.full.calibration

import com.ddiary.ui.full.settings.FixedClock
import com.ddiary.ui.full.settings.RecordingLogger
import com.ddiary.ui.full.settings.SequentialIdGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class CalibrationViewModelTest {
    private val model = withCorrection(rows = listOf(row("r1"), row("r2", excluded = true)))

    @Test
    fun mirrorsTheLiveModelOfThePort() = runViewModelTest {
        val port = FakeCalibrationPort(model)
        val viewModel = viewModel(port)
        advanceUntilIdle()
        assertEquals(model, viewModel.state.value.model)

        val next = CalibrationModel(enabled = false)
        port.emit(next)
        advanceUntilIdle()
        assertEquals(next, viewModel.state.value.model)
    }

    @Test
    fun excludingARowAsksThePortShowsProgressOnThatRowAndThenReportsUpdated() = runViewModelTest {
        val port = FakeCalibrationPort(model).apply { gate = CompletableDeferred() }
        val viewModel = viewModel(port)
        val effects = collectEffects(viewModel)
        advanceUntilIdle()

        viewModel.onUseChanged("r1", use = false)
        runCurrent()
        assertEquals(listOf("r1" to true), port.exclusions)
        assertEquals(setOf("r1"), viewModel.state.value.updating)
        assertTrue(effects.isEmpty())

        port.gate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(emptySet(), viewModel.state.value.updating)
        assertEquals(listOf(CalibrationEffect.ValuesUpdated), effects)
    }

    @Test
    fun includingAnExcludedRowRestoresIt() = runViewModelTest {
        val port = FakeCalibrationPort(model)
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onUseChanged("r2", use = true)
        advanceUntilIdle()

        assertEquals(listOf("r2" to false), port.exclusions)
    }

    @Test
    fun aFailedChangeReportsTheErrorKeepsTheModelAndLogsWithoutDetails() = runViewModelTest {
        val port = FakeCalibrationPort(model).apply { failure = IllegalStateException("check r1 124 mg/dL") }
        val logger = RecordingLogger()
        val viewModel = viewModel(port, logger)
        val effects = collectEffects(viewModel)
        advanceUntilIdle()

        viewModel.onUseChanged("r1", use = false)
        advanceUntilIdle()

        assertEquals(listOf(CalibrationEffect.UpdateFailed), effects)
        assertEquals(emptySet(), viewModel.state.value.updating)
        assertEquals(model, viewModel.state.value.model)
        assertEquals(1, logger.records.size)
        assertEquals("ui.calibration_update_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun aSecondChangeOfTheSameRowWhileItUpdatesIsIgnored() = runViewModelTest {
        val port = FakeCalibrationPort(model).apply { gate = CompletableDeferred() }
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onUseChanged("r1", use = false)
        viewModel.onUseChanged("r1", use = true)
        advanceUntilIdle()

        assertEquals(listOf("r1" to true), port.exclusions)
    }

    @Test
    fun turningTheSettingOffOnlyOpensTheDialogUntilConfirmed() = runViewModelTest {
        val port = FakeCalibrationPort(model)
        val viewModel = viewModel(port)
        val effects = collectEffects(viewModel)
        advanceUntilIdle()

        viewModel.onSettingChanged(enabled = false)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.offDialog)
        assertTrue(port.enabledCalls.isEmpty())

        viewModel.onOffConfirmed()
        advanceUntilIdle()
        assertEquals(listOf(false), port.enabledCalls)
        assertFalse(viewModel.state.value.offDialog)
        assertEquals(listOf(CalibrationEffect.ValuesUpdated), effects)
    }

    @Test
    fun cancellingTheDialogChangesNothing() = runViewModelTest {
        val port = FakeCalibrationPort(model)
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onSettingChanged(enabled = false)
        viewModel.onOffDismissed()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.offDialog)
        assertTrue(port.enabledCalls.isEmpty())
    }

    @Test
    fun turningTheSettingOnNeedsNoDialog() = runViewModelTest {
        val port = FakeCalibrationPort(CalibrationModel(enabled = false))
        val viewModel = viewModel(port)
        val effects = collectEffects(viewModel)
        advanceUntilIdle()

        viewModel.onSettingChanged(enabled = true)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.offDialog)
        assertEquals(listOf(true), port.enabledCalls)
        assertEquals(listOf(CalibrationEffect.ValuesUpdated), effects)
    }

    @Test
    fun aFailedSettingChangeReportsTheErrorAndClosesTheDialog() = runViewModelTest {
        val port = FakeCalibrationPort(model).apply { failure = IllegalStateException("prefs") }
        val viewModel = viewModel(port)
        val effects = collectEffects(viewModel)
        advanceUntilIdle()

        viewModel.onSettingChanged(enabled = false)
        viewModel.onOffConfirmed()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.offDialog)
        assertEquals(listOf(CalibrationEffect.UpdateFailed), effects)
    }

    @Test
    fun confirmingWithoutTheDialogDoesNothing() = runViewModelTest {
        val port = FakeCalibrationPort(model)
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onOffConfirmed()
        advanceUntilIdle()

        assertTrue(port.enabledCalls.isEmpty())
    }

    private fun TestScope.viewModel(port: FakeCalibrationPort, logger: RecordingLogger = RecordingLogger()) =
        CalibrationViewModel(
            port = port,
            idGenerator = SequentialIdGenerator(),
            clock = FixedClock(1_700_000_000_000L),
            logger = logger,
        )

    private fun TestScope.collectEffects(viewModel: CalibrationViewModel): List<CalibrationEffect> {
        val effects = mutableListOf<CalibrationEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.collect { effects += it } }
        return effects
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
