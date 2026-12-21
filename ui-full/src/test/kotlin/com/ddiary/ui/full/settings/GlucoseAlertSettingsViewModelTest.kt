package com.ddiary.ui.full.settings

import com.ddiary.insights.AlertSettings
import com.ddiary.insights.ObserveTargetRangeUseCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class GlucoseAlertSettingsViewModelTest {
    private val store = FakeLevelBSettingsStore()
    private val logger = RecordingLogger()

    private fun viewModel() = GlucoseAlertSettingsViewModel(
        store = store,
        observeTargetRange = ObserveTargetRangeUseCase(store),
        idGenerator = SequentialIdGenerator(),
        clock = FixedClock(1_700_000_000_000L),
        logger = logger,
    )

    @Test
    fun showsTheStoredSettingsAndTheTargetRangeOnceObserved() = runViewModelTest {
        store.emitAlerts(AlertSettings(highEnabled = true, noDataMinutes = 45))
        val viewModel = viewModel()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.settings.highEnabled)
        assertEquals(45, viewModel.state.value.settings.noDataMinutes)
        assertEquals(com.ddiary.insights.TargetRange.DEFAULT, viewModel.state.value.range)
    }

    @Test
    fun aSwitchSavesOnlyItsOwnField() = runViewModelTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onLowEnabledChanged(false)
        advanceUntilIdle()
        viewModel.onHighEnabledChanged(true)
        advanceUntilIdle()

        assertEquals(AlertSettings(lowEnabled = false), store.savedAlerts[0])
        assertEquals(AlertSettings(lowEnabled = false, highEnabled = true), store.savedAlerts[1])
    }

    @Test
    fun theRescuePauseSwitchTurnsTheMinutesOffAndBackToTwentyMinutes() = runViewModelTest {
        store.emitAlerts(AlertSettings(rescuePauseMinutes = 30))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onRescuePauseEnabledChanged(false)
        advanceUntilIdle()
        viewModel.onRescuePauseEnabledChanged(true)
        advanceUntilIdle()

        assertNull(store.savedAlerts[0].rescuePauseMinutes)
        assertEquals(20, store.savedAlerts[1].rescuePauseMinutes)
    }

    @Test
    fun choosingInAPickerSavesOneFieldAndClosesTheDialog() = runViewModelTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onPickerOpen(AlertPicker.NO_DATA)
        assertEquals(AlertPicker.NO_DATA, viewModel.state.value.picker)
        viewModel.onPickerChosen(45)
        advanceUntilIdle()

        assertNull(viewModel.state.value.picker)
        assertEquals(AlertSettings(noDataMinutes = 45), store.savedAlerts.single())
    }

    @Test
    fun cancellingAPickerSavesNothing() = runViewModelTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onPickerOpen(AlertPicker.SOUND)
        viewModel.onPickerCancel()
        advanceUntilIdle()

        assertNull(viewModel.state.value.picker)
        assertTrue(store.savedAlerts.isEmpty())
    }

    @Test
    fun everyPickerOptionBuildsValidSettingsAndChangesOnlyItsField() {
        val base = AlertSettings(highEnabled = true)
        AlertPicker.entries.forEach { picker ->
            picker.options.forEach { option ->
                val changed = picker.apply(base, option)
                assertEquals(option, picker.current(changed), "$picker $option")
            }
        }
        assertEquals(base.copy(noDataMinutes = 60), AlertPicker.NO_DATA.apply(base, 60))
    }

    @Test
    fun aValueOutsideThePickersOptionsIsIgnored() {
        val base = AlertSettings()
        assertEquals(base, AlertPicker.NO_DATA.apply(base, null))
        assertEquals(base, AlertPicker.NO_DATA.apply(base, 5))
        assertEquals(base, AlertPicker.HIGH_REALERT.apply(base, 30))
    }

    @Test
    fun theNoDataPickerHasNoOffOption() {
        assertFalse(AlertPicker.NO_DATA.options.contains(null))
    }

    @Test
    fun aStorageFailureKeepsThePreviousValueAndIsLoggedOnce() = runViewModelTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        store.alertFailure = IllegalStateException("disk full 6.1")

        viewModel.onLowEnabledChanged(false)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.settings.lowEnabled)
        assertTrue(viewModel.state.value.saveFailed)
        val record = logger.records.single()
        assertEquals("ui.alert_settings_write_failed", record.eventCode.value)
        assertFalse(record.toString().contains("6.1"))
    }

    @Test
    fun theNextSuccessfulSaveClearsTheFailureMessage() = runViewModelTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        store.alertFailure = IllegalStateException("x")
        viewModel.onLowEnabledChanged(false)
        advanceUntilIdle()
        store.alertFailure = null

        viewModel.onLowEnabledChanged(false)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.saveFailed)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun cancellationDuringASaveIsRethrownAndNotLogged() = runViewModelTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        store.alertFailure = CancellationException("stop")

        viewModel.onLowEnabledChanged(false)
        advanceUntilIdle()

        assertTrue(logger.records.isEmpty())
        assertFalse(viewModel.state.value.saveFailed)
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
