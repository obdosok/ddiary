package com.ddiary.ui.screen.settings

import com.ddiary.domain.insulin.AirShotWindow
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
class NfcPensViewModelTest {
    @Test
    fun listsThePenWithItsInsulinNameAndLastFourOfTheSerial() = runNfcTest {
        val viewModel = NfcPensHarness().viewModel()
        advanceUntilIdle()

        val row = viewModel.state.value.pens.single()
        assertEquals("Fiasp", row.insulinName)
        assertEquals("1234", row.lastFour)
        assertEquals("NovoPen 6", row.model)
    }

    @Test
    fun noPensGivesTheEmptyList() = runNfcTest {
        val viewModel = NfcPensHarness(pens = emptyList()).viewModel()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.pens.isEmpty())
    }

    @Test
    fun changingTheInsulinWritesTheChoiceAndClosesTheSheet() = runNfcTest {
        val harness = NfcPensHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.onPenClick("SERIAL-1234")
        viewModel.onChangeInsulinClick()
        assertEquals(NfcPenDialog.ChangeInsulin("SERIAL-1234", "fiasp"), viewModel.state.value.dialog)
        viewModel.onInsulinChosen("lantus")
        viewModel.onInsulinSave()
        advanceUntilIdle()

        assertEquals(listOf("SERIAL-1234" to "lantus"), harness.registry.insulinChanges)
        assertNull(viewModel.state.value.dialog)
        assertEquals("Lantus", viewModel.state.value.pens.single().insulinName)
        assertFalse(viewModel.state.value.saveError)
    }

    @Test
    fun aFailedInsulinChangeShowsTheSaveError() = runNfcTest {
        val harness = NfcPensHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        harness.registry.failure = IllegalStateException("disk")

        viewModel.onPenClick("SERIAL-1234")
        viewModel.onChangeInsulinClick()
        viewModel.onInsulinChosen("lantus")
        viewModel.onInsulinSave()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.saveError)
        assertEquals(1, harness.logger.records.size)
    }

    @Test
    fun forgetAsksForConfirmationAndCancelKeepsThePen() = runNfcTest {
        val harness = NfcPensHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.onPenClick("SERIAL-1234")
        viewModel.onForgetClick()
        assertEquals(NfcPenDialog.ForgetConfirm("SERIAL-1234"), viewModel.state.value.dialog)
        viewModel.onDialogDismiss()
        advanceUntilIdle()

        assertTrue(harness.registry.forgotten.isEmpty())
        assertEquals(1, viewModel.state.value.pens.size)
        assertNull(viewModel.state.value.dialog)
    }

    @Test
    fun confirmingForgetRemovesThePen() = runNfcTest {
        val harness = NfcPensHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.onPenClick("SERIAL-1234")
        viewModel.onForgetClick()
        viewModel.onForgetConfirm()
        advanceUntilIdle()

        assertEquals(listOf("SERIAL-1234"), harness.registry.forgotten)
        assertTrue(viewModel.state.value.pens.isEmpty())
        assertNull(viewModel.state.value.dialog)
    }

    @Test
    fun theWindowControlShowsTheStoredValueAndWritesEachChoice() = runNfcTest {
        val harness = NfcPensHarness()
        harness.settings.setAirShotWindowMinutes(5)
        harness.settings.savedAirShotWindows.clear()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        assertEquals(AirShotWindow(5), viewModel.state.value.airShotWindow)

        listOf(1, 2, 3).forEach { minutes ->
            viewModel.onAirShotWindowSelected(AirShotWindow(minutes))
            advanceUntilIdle()
        }

        assertEquals(listOf(1, 2, 3), harness.settings.savedAirShotWindows)
        assertEquals(AirShotWindow(3), viewModel.state.value.airShotWindow)
    }

    @Test
    fun nfcStateIsReadAtStartAndOnEveryResume() = runNfcTest {
        val harness = NfcPensHarness(nfc = NfcState.OFF)
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        assertEquals(NfcState.OFF, viewModel.state.value.nfc)

        harness.system.state = NfcState.ON
        viewModel.onResumed()
        assertEquals(NfcState.ON, viewModel.state.value.nfc)

        harness.system.state = NfcState.MISSING
        viewModel.onResumed()
        assertEquals(NfcState.MISSING, viewModel.state.value.nfc)
    }

    private fun runNfcTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
