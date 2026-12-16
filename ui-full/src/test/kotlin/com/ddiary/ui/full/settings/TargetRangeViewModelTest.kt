package com.ddiary.ui.full.settings

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.BoundError
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TargetRangeCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class TargetRangeViewModelTest {
    @Test
    fun observesTheCurrentRangeFromTheUseCase() = runViewModelTest {
        val initial = TargetRange(GlucoseValue.fromMgDl(80.0), GlucoseValue.fromMgDl(160.0))
        val viewModel = TargetRangeHarness(initial).viewModel()
        advanceUntilIdle()

        assertEquals(initial, viewModel.state.value.range)
        assertNull(viewModel.state.value.dialog)
    }

    @Test
    fun openingPrefillsBothFieldsInTheDisplayUnit() = runViewModelTest {
        val viewModel = TargetRangeHarness().viewModel()
        advanceUntilIdle()

        viewModel.onOpen(DisplayUnit.MG_DL)
        val mgDialog = assertNotNull(viewModel.state.value.dialog)
        assertEquals("70", mgDialog.lowText)
        assertEquals("180", mgDialog.highText)
        assertEquals(DisplayUnit.MG_DL, mgDialog.unit)
        assertIs<TargetRangeCheck.Valid>(mgDialog.validation)

        viewModel.onCancel()
        viewModel.onOpen(DisplayUnit.MMOL_L)
        val mmolDialog = assertNotNull(viewModel.state.value.dialog)
        assertEquals("3.9", mmolDialog.lowText)
        assertEquals("10.0", mmolDialog.highText)
        assertEquals(DisplayUnit.MMOL_L, mmolDialog.unit)
        assertIs<TargetRangeCheck.Valid>(mmolDialog.validation)
    }

    @Test
    fun openingInRussianUsesTheDecimalComma() = runViewModelTest {
        val viewModel = TargetRangeHarness(locale = java.util.Locale.forLanguageTag("ru")).viewModel()
        advanceUntilIdle()

        viewModel.onOpen(DisplayUnit.MMOL_L)
        val dialog = assertNotNull(viewModel.state.value.dialog)
        assertEquals("3,9", dialog.lowText)
        assertEquals("10,0", dialog.highText)
    }

    @Test
    fun validationReportsMissingBoundsOutOfBoundsAndOrderErrors() = runViewModelTest {
        val harness = TargetRangeHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MG_DL)

        viewModel.onLowChanged("")
        assertEquals(
            TargetRangeCheck.Invalid(low = BoundError.MISSING, high = null, orderError = false),
            viewModel.state.value.dialog?.validation,
        )
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertTrue(harness.store.saved.isEmpty())
        assertTrue(harness.idGenerator.issued.isEmpty())

        viewModel.onLowChanged("20")
        assertEquals(
            TargetRangeCheck.Invalid(low = BoundError.OUT_OF_BOUNDS, high = null, orderError = false),
            viewModel.state.value.dialog?.validation,
        )
        viewModel.onLowChanged("70")
        viewModel.onHighChanged("600")
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = BoundError.OUT_OF_BOUNDS, orderError = false),
            viewModel.state.value.dialog?.validation,
        )
        viewModel.onHighChanged("200")
        viewModel.onLowChanged("250")
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = null, orderError = true),
            viewModel.state.value.dialog?.validation,
        )
        viewModel.onLowChanged("90")
        assertIs<TargetRangeCheck.Valid>(viewModel.state.value.dialog?.validation)
    }

    @Test
    fun resetFillsTheDefaultsWithoutSavingUntilSave() = runViewModelTest {
        val initial = TargetRange(GlucoseValue.fromMgDl(80.0), GlucoseValue.fromMgDl(160.0))
        val harness = TargetRangeHarness(initial)
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MMOL_L)
        viewModel.onLowChanged("4.5")

        viewModel.onReset()
        val dialog = assertNotNull(viewModel.state.value.dialog)
        assertEquals("3.9", dialog.lowText)
        assertEquals("10.0", dialog.highText)
        assertIs<TargetRangeCheck.Valid>(dialog.validation)
        assertTrue(harness.store.saved.isEmpty())

        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertNull(viewModel.state.value.dialog)
        val saved = harness.store.saved.single()
        assertEquals(70.0, saved.low.mgDl)
        assertEquals(180.0, saved.high.mgDl)
    }

    @Test
    fun cancellingClosesWithoutSavingAndReopeningShowsTheCurrentRange() = runViewModelTest {
        val harness = TargetRangeHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MG_DL)
        viewModel.onLowChanged("90")

        viewModel.onCancel()

        assertNull(viewModel.state.value.dialog)
        assertTrue(harness.store.saved.isEmpty())
        viewModel.onOpen(DisplayUnit.MG_DL)
        assertEquals("70", viewModel.state.value.dialog?.lowText)
    }

    @Test
    fun savingValidValuesClosesTheDialogAndStoresTheRange() = runViewModelTest {
        val harness = TargetRangeHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MG_DL)
        viewModel.onLowChanged("80")
        viewModel.onHighChanged("140")

        viewModel.onSaveClicked()
        advanceUntilIdle()

        val saved = harness.store.saved.single()
        assertEquals(80.0, saved.low.mgDl)
        assertEquals(140.0, saved.high.mgDl)
        assertNull(viewModel.state.value.dialog)
        assertEquals(1, harness.idGenerator.issued.size)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun unchangedMmolFieldsKeepTheOriginalStoredValues() = runViewModelTest {
        val harness = TargetRangeHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MMOL_L)
        assertEquals("3.9", viewModel.state.value.dialog?.lowText)
        assertEquals("10.0", viewModel.state.value.dialog?.highText)

        viewModel.onSaveClicked()
        advanceUntilIdle()

        val saved = harness.store.saved.single()
        assertEquals(70.0, saved.low.mgDl)
        assertEquals(180.0, saved.high.mgDl)
    }

    @Test
    fun editingOneMmolFieldKeepsTheUnchangedStoredBound() = runViewModelTest {
        val harness = TargetRangeHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MMOL_L)
        viewModel.onLowChanged("4.0")

        viewModel.onSaveClicked()
        advanceUntilIdle()

        val saved = harness.store.saved.single()
        assertEquals(GlucoseValue.fromMmolL(4.0).mgDl, saved.low.mgDl)
        assertEquals(180.0, saved.high.mgDl)
    }

    @Test
    fun doubleSaveAndCancelAreIgnoredWhileSaving() = runViewModelTest {
        val harness = TargetRangeHarness()
        val gate = CompletableDeferred<Unit>()
        harness.store.saveGate = gate
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MG_DL)

        viewModel.onSaveClicked()
        viewModel.onSaveClicked()
        viewModel.onCancel()
        advanceUntilIdle()

        val savingDialog = assertNotNull(viewModel.state.value.dialog)
        assertTrue(savingDialog.saving)
        assertFalse(savingDialog.saveError)
        assertEquals(1, harness.store.attempts)
        assertEquals(1, harness.idGenerator.issued.size)

        gate.complete(Unit)
        advanceUntilIdle()

        assertNull(viewModel.state.value.dialog)
        assertEquals(1, harness.store.saved.size)
    }

    @Test
    fun storageFailureKeepsTypedValuesAndLogsOnceThroughTheUseCase() = runViewModelTest {
        val harness = TargetRangeHarness()
        harness.store.failure = IllegalStateException("disk full")
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MG_DL)
        viewModel.onLowChanged("90")
        viewModel.onHighChanged("150")

        viewModel.onSaveClicked()
        advanceUntilIdle()

        val dialog = assertNotNull(viewModel.state.value.dialog)
        assertFalse(dialog.saving)
        assertTrue(dialog.saveError)
        assertEquals("90", dialog.lowText)
        assertEquals("150", dialog.highText)
        assertTrue(harness.store.saved.isEmpty())
        assertEquals(1, harness.logger.records.size)
        assertEquals("insights.target_range_write_failed", harness.logger.records.single().eventCode.value)
    }

    @Test
    fun unexpectedFailureIsNotSwallowed() {
        var saving = false
        var saveError = true
        val failure = runCatching {
            runViewModelTest {
                val harness = TargetRangeHarness()
                harness.store.failure = IllegalStateException("disk full")
                harness.logger.throwOnLog = IllegalStateException("logger failed")
                val viewModel = harness.viewModel()
                advanceUntilIdle()
                viewModel.onOpen(DisplayUnit.MG_DL)
                viewModel.onLowChanged("90")

                viewModel.onSaveClicked()
                advanceUntilIdle()

                val dialog = assertNotNull(viewModel.state.value.dialog)
                saving = dialog.saving
                saveError = dialog.saveError
            }
        }.exceptionOrNull()

        assertTrue(saving)
        assertFalse(saveError)
        assertEquals("logger failed", failure?.message)
    }

    @Test
    fun cancellationIsRethrownInsteadOfShownAsASaveError() = runViewModelTest {
        val harness = TargetRangeHarness()
        harness.store.failure = CancellationException("cancelled")
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MG_DL)

        viewModel.onSaveClicked()
        advanceUntilIdle()

        val dialog = assertNotNull(viewModel.state.value.dialog)
        assertTrue(dialog.saving)
        assertFalse(dialog.saveError)
        assertEquals(1, harness.store.attempts)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun anUnchangedBoundRoundedDownConflictsWithATypedOtherBound() = runViewModelTest {
        val stored = TargetRange(GlucoseValue.fromMgDl(70.5), GlucoseValue.fromMgDl(180.0))
        val harness = TargetRangeHarness(stored)
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MG_DL)
        assertEquals("70", viewModel.state.value.dialog?.lowText)

        viewModel.onHighChanged("70.2")
        assertIs<TargetRangeCheck.Valid>(viewModel.state.value.dialog?.validation)

        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertEquals(
            TargetRangeCheck.Invalid(low = null, high = null, orderError = true),
            viewModel.state.value.dialog?.validation,
        )
        assertTrue(harness.store.saved.isEmpty())
        assertTrue(harness.idGenerator.issued.isEmpty())
    }

    @Test
    fun lateSavedResultDoesNotAffectAReopenedDialog() = runViewModelTest {
        val harness = TargetRangeHarness()
        val gate = CompletableDeferred<Unit>()
        harness.store.saveGate = gate
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MG_DL)
        viewModel.onLowChanged("90")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        viewModel.onOpen(DisplayUnit.MG_DL)
        viewModel.onLowChanged("100")
        gate.complete(Unit)
        advanceUntilIdle()

        val dialog = assertNotNull(viewModel.state.value.dialog)
        assertFalse(dialog.saving)
        assertFalse(dialog.saveError)
        assertEquals("100", dialog.lowText)
        assertEquals(1, harness.store.saved.size)
    }

    @Test
    fun lateStorageFailureDoesNotAffectAReopenedDialog() = runViewModelTest {
        val harness = TargetRangeHarness()
        val gate = CompletableDeferred<Unit>()
        harness.store.saveGate = gate
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onOpen(DisplayUnit.MG_DL)
        viewModel.onSaveClicked()
        advanceUntilIdle()
        harness.store.failure = IllegalStateException("disk full")

        viewModel.onOpen(DisplayUnit.MG_DL)
        viewModel.onLowChanged("100")
        gate.complete(Unit)
        advanceUntilIdle()

        val dialog = assertNotNull(viewModel.state.value.dialog)
        assertFalse(dialog.saving)
        assertFalse(dialog.saveError)
        assertEquals("100", dialog.lowText)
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
