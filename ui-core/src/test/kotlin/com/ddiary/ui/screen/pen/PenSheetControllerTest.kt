package com.ddiary.ui.screen.pen

import com.ddiary.diary.PenImportWindow
import com.ddiary.domain.SourceId
import com.ddiary.ui.screen.composer.FIASP
import com.ddiary.ui.screen.composer.HUMALOG
import com.ddiary.ui.screen.composer.LANTUS
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PenSheetControllerTest {
    private val unknownPenScan = penScan(
        penReading(minutesAgo = 20, units = 1.0),
        penReading(minutesAgo = 19, units = 6.0),
    )

    @Test
    fun aStartedReadShowsReadingAndCannotBeDismissed() {
        val harness = PenSheetHarness()
        harness.controller.onReadEvent(PenReadEvent.Started(1))
        harness.controller.onDismiss()
        assertEquals(PenSheetUiState.Reading, harness.controller.state.value)
    }

    @Test
    fun anUnknownPenOpensNewPenWithVisibleInsulinsByCategoryAndTheDefaultWindow() {
        val harness = PenSheetHarness()
        harness.read(1, unknownPenScan)

        val state = assertIs<PenSheetUiState.NewPen>(harness.controller.state.value)
        assertEquals("NovoPen 6", state.model)
        assertEquals("3456", state.serialTail)
        assertEquals(2, state.doseCount)
        assertEquals(listOf(FIASP, HUMALOG), state.bolusInsulins.map { it.id })
        assertEquals(listOf(LANTUS), state.basalInsulins.map { it.id })
        assertEquals(FIASP, state.selectedInsulinId)
        assertEquals(PenImportWindow.LAST_7_DAYS, state.window)
        assertTrue(harness.registry.remembered.isEmpty())
        assertTrue(harness.insulin.imported.isEmpty())
    }

    @Test
    fun saveRemembersThePenAndImportsOnceEvenOnADoubleTap() {
        val harness = PenSheetHarness()
        harness.registry.rememberGate = CompletableDeferred()
        harness.read(1, unknownPenScan)
        harness.controller.onInsulinSelected(HUMALOG)

        harness.controller.onSave()
        harness.controller.onSave()
        harness.registry.rememberGate?.complete(Unit)

        assertEquals(listOf(HUMALOG), harness.registry.remembered.map { it.insulinId })
        assertEquals(2, harness.insulin.imported.size)
        val result = assertIs<PenSheetUiState.Result>(harness.controller.state.value)
        assertEquals("Humalog", result.insulinName)
        assertEquals(listOf(false, true), result.doses.map { it.isAirShot })
        assertEquals(listOf("6", "1"), result.doses.map { it.doseText })
    }

    @Test
    fun theAllWindowImportsDosesOlderThanSevenDays() {
        val old = penReading(minutesAgo = 9L * 24 * 60, units = 3.0)
        val scan = penScan(old, penReading(minutesAgo = 30, units = 4.0))

        val last7 = PenSheetHarness().apply { read(1, scan) }
        last7.controller.onSave()
        assertEquals(1, last7.insulin.imported.size)

        val all = PenSheetHarness().apply { read(1, scan) }
        all.controller.onWindowSelected(PenImportWindow.ALL)
        all.controller.onSave()
        assertEquals(2, all.insulin.imported.size)
    }

    @Test
    fun cancelWritesNothingAndClosesTheSheet() {
        val harness = PenSheetHarness()
        harness.read(1, unknownPenScan)

        harness.controller.onDismiss()

        assertEquals(PenSheetUiState.Hidden, harness.controller.state.value)
        assertTrue(harness.registry.remembered.isEmpty())
        assertTrue(harness.insulin.imported.isEmpty())
    }

    @Test
    fun aRememberedPenImportsAtOnceAndListsTheNewDoses() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.read(1, unknownPenScan)

        val result = assertIs<PenSheetUiState.Result>(harness.controller.state.value)
        assertEquals("Fiasp", result.insulinName)
        assertEquals(2, result.doses.size)
        assertEquals(0, result.alreadyInDiary)
        assertTrue(result.alreadyRows.isEmpty())
        assertEquals(null, result.site)
    }

    @Test
    fun theAirShotSwitchWritesThroughTheToggleUseCase() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.read(1, unknownPenScan)
        val row = assertIs<PenSheetUiState.Result>(harness.controller.state.value).doses[0]

        harness.controller.onAirShotToggled(row.recordId)

        val result = assertIs<PenSheetUiState.Result>(harness.controller.state.value)
        assertEquals(listOf(true, true), result.doses.map { it.isAirShot })
        assertEquals(row.recordId, harness.insulin.base.updated.single().id)
        assertTrue(harness.insulin.base.updated.single().isAirShot)
    }

    @Test
    fun undoImportDeletesExactlyTheNewRecordsAndClosesTheSheet() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.read(1, unknownPenScan)
        val ids = harness.insulin.imported.map { it.id }

        harness.controller.onUndoImport()

        assertEquals(ids.reversed(), harness.insulin.base.softDeleted)
        assertEquals(PenSheetUiState.Hidden, harness.controller.state.value)
    }

    @Test
    fun aReadWithNothingNewReportsTheDosesAlreadyInTheDiary() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.insulin.seed(listOf(harness.manualDose(minutesAgo = 20, units = 4.0)))
        harness.read(1, penScan(penReading(minutesAgo = 20, units = 4.0)))

        val result = assertIs<PenSheetUiState.Result>(harness.controller.state.value)
        assertTrue(result.doses.isEmpty())
        assertEquals(1, result.alreadyInDiary)
        assertEquals(listOf(SourceId.MANUAL), result.alreadyRows.map { it.source })
        harness.controller.onUndoImport()
        assertIs<PenSheetUiState.Result>(harness.controller.state.value)
    }

    @Test
    fun onlyAlreadyInDiaryDosesOfTheLast24HoursGetRowsButAllAreCounted() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        val recent = harness.manualDose(minutesAgo = 20, units = 4.0)
        val old = harness.manualDose(minutesAgo = 30 * 60, units = 2.0)
        harness.insulin.seed(listOf(recent, old))
        harness.read(
            1,
            penScan(penReading(minutesAgo = 20, units = 4.0), penReading(minutesAgo = 30 * 60, units = 2.0)),
        )

        val result = assertIs<PenSheetUiState.Result>(harness.controller.state.value)
        assertEquals(2, result.alreadyInDiary)
        assertEquals(listOf("4"), result.alreadyRows.map { it.doseText })
    }

    @Test
    fun eachReadFailureShowsItsErrorState() {
        val expected = mapOf(
            PenReadFailure.TAG_LOST to PenSheetError.TAG_LOST,
            PenReadFailure.NOT_A_PEN to PenSheetError.NOT_A_PEN,
            PenReadFailure.UNSUPPORTED to PenSheetError.UNSUPPORTED,
            PenReadFailure.MALFORMED to PenSheetError.GENERIC,
        )
        expected.forEach { (reason, error) ->
            val harness = PenSheetHarness()
            harness.controller.onReadEvent(PenReadEvent.Started(1))
            harness.controller.onReadEvent(PenReadEvent.Failed(1, reason))
            assertEquals(PenSheetUiState.Error(error), harness.controller.state.value)
            harness.controller.onDismiss()
            assertEquals(PenSheetUiState.Hidden, harness.controller.state.value)
        }
    }

    @Test
    fun aStorageFailureShowsTheGenericErrorAndLogsOnce() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.insulin.importFailure = IllegalStateException("disk")

        harness.read(1, unknownPenScan)

        assertEquals(PenSheetUiState.Error(PenSheetError.GENERIC), harness.controller.state.value)
        assertTrue(harness.logger.records.any { it.eventCode.value == "ui.nfc_pen_failed" })
    }

    @Test
    fun aLateResultForAnOlderReadIsDropped() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.controller.onReadEvent(PenReadEvent.Started(1))
        harness.controller.onReadEvent(PenReadEvent.Started(2))

        harness.controller.onReadEvent(PenReadEvent.Finished(1, unknownPenScan))
        harness.controller.onReadEvent(PenReadEvent.Failed(1, PenReadFailure.TAG_LOST))

        assertEquals(PenSheetUiState.Reading, harness.controller.state.value)
        assertTrue(harness.insulin.imported.isEmpty())
    }

    @Test
    fun aSecondTapReplacesTheOpenSheetWithReading() {
        val harness = PenSheetHarness()
        harness.read(1, unknownPenScan)
        assertIs<PenSheetUiState.NewPen>(harness.controller.state.value)

        harness.controller.onReadEvent(PenReadEvent.Started(2))

        assertEquals(PenSheetUiState.Reading, harness.controller.state.value)
    }
}
