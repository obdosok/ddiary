package com.ddiary.ui.screen.composer

import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

class ComposerMealRepeatTest {
    private val now = epochMs(2026, 12, 14, 12, 30)

    @Test
    fun repeatFromTheManualEditorOpensANewRecordAtTheCurrentTimeAndLeavesTheSourceUntouched() = runMealFormTest {
        val (viewModel, repository) = openedEditor(storedMeal())

        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertNull(state.editingRecordId)
        assertNull(state.importedMeal)
        assertEquals(now, state.time.selected.utcEpochMs)
        assertEquals(now, state.time.opening.utcEpochMs)
        assertEquals("Porridge", state.meal.description)
        assertEquals(1.0, state.meal.portionFactor)
        assertEquals(storedMeal().meal.duration, state.meal.duration)
        val component = state.meal.components.single()
        assertEquals("Oats", component.nameText)
        assertEquals(1.0 / 3.0 * 1.5, component.countExact)
        val scaled = storedMeal().meal.components.map { it.scale(1.5) }
        assertEquals(scaled, listOf(requireNotNull(component.toMealComponentOrNull())))

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val logged = repository.inserted.single { it.id != STORED_MEAL_ID }
        assertEquals(now, logged.eventTime.utcEpochMs)
        assertEquals(scaled, logged.meal.components)
        assertEquals(1.0, logged.meal.portionFactor)
        assertEquals(storedMeal().meal, repository.findActiveById(STORED_MEAL_ID)?.meal)
        assertTrue(repository.updated.isEmpty())
        assertEquals(emptyList(), logged.photoRefs)
    }

    @Test
    fun repeatFromTheImportedViewKeepsProteinAndFatEmptyAndSaveWaitsUntilTheyAreTyped() = runMealFormTest {
        val source = importedMeal(carbs = 41.0, protein = null, fat = null, time = EventTime(now - HOUR, 0))
        val (viewModel, repository) = openedEditor(source)

        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNull(state.editingRecordId)
        assertNull(state.importedMeal)
        assertEquals("Beet soup", state.meal.description)
        assertEquals(now, state.time.selected.utcEpochMs)
        val portion = state.meal.components.single()
        assertEquals("Beet soup", portion.nameText)
        assertEquals(NaturalUnit.PORTION, portion.unit)
        assertEquals(MacroSource.HISTORY, portion.macroSource)
        assertEquals(41.0, portion.carbsExact)
        assertEquals("", portion.proteinText)
        assertNull(portion.proteinExact)
        assertEquals("", portion.fatText)
        assertNull(portion.fatExact)

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertTrue(repository.inserted.isEmpty())
        assertTrue(viewModel.state.value.isOpen)
        val errors = assertNotNull(viewModel.state.value.meal.errors[portion.key])
        assertNotNull(errors.protein)
        assertNotNull(errors.fat)
        assertNull(errors.carbs)

        viewModel.mealForm.onComponentProteinChanged(portion.key, "12")
        viewModel.mealForm.onComponentFatChanged(portion.key, "0")
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val logged = repository.inserted.single()
        val component = logged.meal.components.single()
        assertEquals(41.0, component.macrosPerUnit.carbsGrams)
        assertEquals(12.0, component.macrosPerUnit.proteinGrams)
        assertEquals(0.0, component.macrosPerUnit.fatGrams)
        assertEquals(now, logged.eventTime.utcEpochMs)
        assertFalse(logged.id == IMPORTED_MEAL_ID)
        assertEquals(source, repository.findActiveById(IMPORTED_MEAL_ID))
    }

    @Test
    fun repeatOfAnImportedMealWithoutCarbsPutsTheTextIntoTheFieldAndNoComponents() = runMealFormTest {
        val (viewModel, _) = openedEditor(importedMeal(carbs = null, protein = 5.0, fat = null))

        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()

        assertEquals("Beet soup", viewModel.state.value.meal.search.query)
        assertEquals("", viewModel.state.value.meal.description)
        assertTrue(viewModel.state.value.meal.components.isEmpty())
    }

    @Test
    fun aDirtyEditorAsksToDiscardFirstThenRepeatsTheSavedMealNotTheEdits() = runMealFormTest {
        val (viewModel, repository) = openedEditor(storedMeal())
        viewModel.mealForm.onDescriptionChanged("Edited, unsaved")

        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()

        var state = viewModel.state.value
        assertTrue(state.discardDialogVisible)
        assertTrue(state.pendingRepeat)
        assertEquals(STORED_MEAL_ID, state.editingRecordId)

        assertNull(viewModel.onDiscardConfirmed())
        advanceUntilIdle()

        state = viewModel.state.value
        assertNull(state.editingRecordId)
        assertFalse(state.discardDialogVisible)
        assertFalse(state.pendingRepeat)
        assertEquals("Porridge", state.meal.description)
        assertTrue(repository.updated.isEmpty())
    }

    @Test
    fun keepingTheEditsCancelsThePendingRepeat() = runMealFormTest {
        val (viewModel, _) = openedEditor(storedMeal())
        viewModel.mealForm.onDescriptionChanged("Edited, unsaved")
        viewModel.repeatMeal.onRequested()

        viewModel.onDiscardDismissed()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.pendingRepeat)
        assertEquals(STORED_MEAL_ID, state.editingRecordId)
        assertEquals("Edited, unsaved", state.meal.description)
    }

    @Test
    fun aDoubleTapRepeatsOnceAndALaterSaveLogsOneMeal() = runMealFormTest {
        val (viewModel, repository) = openedEditor(storedMeal())

        viewModel.repeatMeal.onRequested()
        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()
        viewModel.repeatMeal.onRequested()
        viewModel.mealForm.onSaveClicked()
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.meal.components.size)
        assertEquals(1, repository.inserted.count { it.id != STORED_MEAL_ID })
    }

    @Test
    fun aCompletionAfterTheSheetClosedIsIgnored() = runMealFormTest {
        val (viewModel, repository) = openedEditor(storedMeal())

        viewModel.repeatMeal.onRequested()
        viewModel.onDismissRequested()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertTrue(repository.inserted.none { it.id != STORED_MEAL_ID })
    }

    @Test
    fun aCompletionAfterANewSheetOpenedDoesNotFillIt() = runMealFormTest {
        val (viewModel, _) = openedEditor(storedMeal())

        viewModel.repeatMeal.onRequested()
        viewModel.onOpened()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.meal.components.isEmpty())
        assertEquals("", viewModel.state.value.meal.description)
    }

    @Test
    fun aMealDeletedMeanwhileLeavesTheEditorAsItWas() = runMealFormTest {
        val (viewModel, repository) = openedEditor(storedMeal())
        repository.softDelete(STORED_MEAL_ID, 1L)

        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()

        assertEquals(STORED_MEAL_ID, viewModel.state.value.editingRecordId)
    }

    @Test
    fun aFailedReadIsLoggedOnceAndTheEditorStaysOpen() = runMealFormTest {
        val logger = FakeLogger()
        val (viewModel, repository) = openedEditor(storedMeal(), logger)
        repository.findFailure = IllegalStateException("disk")

        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()

        assertEquals(STORED_MEAL_ID, viewModel.state.value.editingRecordId)
        assertEquals(listOf("ui.meal_repeat_failed"), logger.records.map { it.eventCode.value })
        repository.findFailure = null
        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()
        assertNull(viewModel.state.value.editingRecordId)
    }

    @Test
    fun repeatIsIgnoredOutsideAnOpenMealRecord() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()

        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isOpen)
        assertNull(viewModel.state.value.editingRecordId)
        assertFalse(viewModel.state.value.discardDialogVisible)
    }

    @Test
    fun theUndoOfTheRepeatSaveSoftDeletesOnlyTheNewMeal() = runMealFormTest {
        val (viewModel, repository) = openedEditor(storedMeal())
        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val newId = repository.inserted.single { it.id != STORED_MEAL_ID }.id
        assertEquals(listOf(newId), repository.softDeleted)
        assertNotNull(repository.findActiveById(STORED_MEAL_ID))
    }

    private fun TestScope.openedEditor(
        meal: com.ddiary.diary.MealReading,
        logger: FakeLogger = FakeLogger(),
    ): Pair<ComposerViewModel, FakeMealRepository> {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(
            clock = FakeClock(now),
            insulin = InsulinFakes(meal = repository),
            logger = logger,
        )
        viewModel.openMeal(meal, repository)
        advanceUntilIdle()
        return viewModel to repository
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}
