package com.ddiary.ui.screen.composer

import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

class ComposerImportedMealTest {
    @Test
    fun opensTheReadOnlyMealModeWithTheReportedValuesAndUnreportedStaysNull() = runMealFormTest {
        val (viewModel, _) = openedImported()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals(IMPORTED_MEAL_ID, state.editingRecordId)
        assertEquals(ComposerTab.MEAL, state.selectedTab)
        assertEquals(
            ImportedMealUi("Beet soup", 41.0, 12.5, null, SourceId.LOCAL_COMPANION),
            state.importedMeal,
        )
    }

    @Test
    fun anImportedMealWithoutCarbsKeepsCarbsNullNeverZero() = runMealFormTest {
        val (viewModel, _) = openedImported(importedMeal(carbs = null, protein = null))

        assertNull(assertNotNull(viewModel.state.value.importedMeal).carbsGrams)
    }

    @Test
    fun theTabsStayLockedAndDismissAndCancelCloseWithoutADiscardDialog() = runMealFormTest {
        val (viewModel, _) = openedImported()

        viewModel.onTabSelected(ComposerTab.GLUCOSE)
        assertEquals(ComposerTab.MEAL, viewModel.state.value.selectedTab)
        assertFalse(viewModel.onDismissRequested())

        val state = viewModel.state.value
        assertFalse(state.isOpen)
        assertFalse(state.discardDialogVisible)
        assertNull(state.importedMeal)
    }

    @Test
    fun showOnChartReturnsTheStoredTimeAndOffsetAndCloses() = runMealFormTest {
        val time = EventTime(epochMs(2026, 12, 14, 12, 30), utcOffsetSeconds = 7_200)
        val (viewModel, _) = openedImported(importedMeal(time = time))

        assertEquals(time, viewModel.onShowOnChart())
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun deleteNamesTheMealWithTheCompanionSourceThenUndoRestoresIt() = runMealFormTest {
        val (viewModel, repository) = openedImported()

        viewModel.recordActions.onDeleteRequested()
        val prompt = assertNotNull(viewModel.state.value.deletePrompt) as DeleteRecordPrompt.Meal
        assertEquals("41", prompt.carbsText)
        assertEquals(SourceId.LOCAL_COMPANION, prompt.source)
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        assertEquals(listOf(IMPORTED_MEAL_ID), repository.softDeleted)
        assertFalse(viewModel.state.value.isOpen)
        assertNull(repository.findActiveById(IMPORTED_MEAL_ID))
        viewModel.recordActions.onUndo()
        advanceUntilIdle()
        assertNotNull(repository.findActiveById(IMPORTED_MEAL_ID))
    }

    @Test
    fun aSecondConfirmWhileDeletingIsIgnored() = runMealFormTest {
        val (viewModel, repository) = openedImported()
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        assertEquals(1, repository.softDeleted.size)
    }

    @Test
    fun aFailedDeleteKeepsTheViewOpenWithTheErrorAndNothingIsDeleted() = runMealFormTest {
        val (viewModel, repository) = openedImported()
        repository.softDeleteFailure = IllegalStateException("disk")
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertTrue(state.deleteErrorVisible)
        assertFalse(state.isDeleting)
        assertNotNull(repository.findActiveById(IMPORTED_MEAL_ID))
    }

    @Test
    fun aFailedLoadLeavesTheSheetClosed() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.onEditOpened("missing")
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertNull(viewModel.state.value.importedMeal)
    }

    private fun TestScope.openedImported(
        meal: MealReading = importedMeal(),
    ): Pair<ComposerViewModel, FakeMealRepository> {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(meal, repository)
        advanceUntilIdle()
        return viewModel to repository
    }
}
