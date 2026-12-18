package com.ddiary.ui.screen.composer

import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle

class ComposerMealEditorTest {
    @Test
    fun openingAManualMealPrefillsTheStoredValuesExactlyAndIsNotDirty() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        val stored = storedMeal()

        viewModel.openMeal(stored, repository)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals(STORED_MEAL_ID, state.editingRecordId)
        assertEquals(ComposerTab.MEAL, state.selectedTab)
        assertEquals(stored.eventTime, state.time.opening)
        assertEquals(stored.eventTime, state.time.selected)
        val meal = state.meal
        assertEquals("Porridge", meal.description)
        assertEquals(1.5, meal.portionFactor)
        assertEquals(MealDuration.ABOUT_15, meal.duration)
        assertEquals(meal.components, meal.openingComponents)
        val draft = meal.components.single()
        assertEquals("Oats", draft.nameText)
        assertEquals(1.0 / 3.0, draft.countExact)
        assertEquals(1.0 / 3.0, draft.carbsExact)
        assertEquals(3.25, draft.proteinExact)
        assertEquals(1.5, draft.fatExact)
        assertEquals(NaturalUnit.SLICE, draft.unit)
        assertEquals(35.0, draft.gramsPerUnit)
        assertEquals("35", draft.gramsText)
        assertEquals(MealTexture.SOFT, draft.texture)
        assertTrue(draft.isDish)
        assertEquals(MacroSource.MANUAL, draft.macroSource)
        assertFalse(meal.isEmptyNewForm(editing = true))
        assertFalse(viewModel.onDismissRequested())
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun savingAnUntouchedEditorClosesWithoutWritingOrSavedEffect() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        val effects = mutableListOf<ComposerUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        viewModel.openMeal(storedMeal(), repository)
        advanceUntilIdle()

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertTrue(repository.updated.isEmpty())
        assertTrue(repository.inserted.isEmpty())
        assertFalse(viewModel.state.value.isOpen)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun aTimeOnlyEditWritesTheExactDoublesBackWithTheNewTime() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        val stored = storedMeal()
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()
        viewModel.timeChip.onEarlierClicked(30)
        val selected = viewModel.state.value.time.selected

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val written = repository.updated.single()
        assertEquals(stored.meal, written.meal)
        assertEquals(selected, written.eventTime)
        assertEquals(1.0 / 3.0, written.meal.components.single().unitCount)
        assertEquals(1.0 / 3.0, written.meal.components.single().macrosPerUnit.carbsGrams)
    }

    @Test
    fun aDescriptionOnlyEditWritesTheExactDoublesBackWithTheStoredTime() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        val stored = storedMeal()
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()
        viewModel.mealForm.onDescriptionChanged("Porridge with berries")

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val written = repository.updated.single()
        assertEquals("Porridge with berries", written.meal.text)
        assertEquals(stored.meal.components, written.meal.components)
        assertEquals(stored.eventTime, written.eventTime)
    }

    @Test
    fun anEditedMealIsWrittenThroughEditWithNewValuesNewTimeAndUnchangedProvenance() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        val stored = storedMeal()
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()
        viewModel.timeChip.onEarlierClicked(30)
        val selected = viewModel.state.value.time.selected
        assertEquals(stored.eventTime.utcEpochMs - 30 * 60_000L, selected.utcEpochMs)
        viewModel.mealForm.onDescriptionChanged("Porridge with berries")
        viewModel.mealForm.onComponentCarbsChanged(viewModel.state.value.meal.components.single().key, "20")

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val written = repository.updated.single()
        assertEquals("Porridge with berries", written.meal.text)
        assertEquals(20.0, written.meal.components.single().macrosPerUnit.carbsGrams)
        assertEquals(selected, written.eventTime)
        assertEquals(SourceId.MANUAL, written.source)
        assertNull(written.externalId)
        assertEquals(stored.id, written.id)
        assertEquals(1.5, written.meal.portionFactor)
    }

    @Test
    fun aTimeShiftMakesTheMealEditorDirtyAndTheDiscardDialogAsks() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(storedMeal(), repository)
        advanceUntilIdle()

        viewModel.timeChip.onEarlierClicked(15)
        assertTrue(viewModel.onDismissRequested())

        assertTrue(viewModel.state.value.discardDialogVisible)
        assertTrue(viewModel.state.value.isOpen)
        viewModel.onDiscardConfirmed()
        assertFalse(viewModel.state.value.isOpen)
        assertTrue(repository.updated.isEmpty())
    }

    @Test
    fun editingADescriptionMakesTheEditorDirty() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(storedMeal(), repository)
        advanceUntilIdle()

        viewModel.mealForm.onDescriptionChanged("Other")

        assertTrue(viewModel.onDismissRequested())
        assertTrue(viewModel.state.value.discardDialogVisible)
    }

    @Test
    fun anImportedMealOpensTheReadOnlyViewNotTheEditorForm() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))

        viewModel.openMeal(storedMeal(components = emptyList(), source = SourceId.LOCAL_COMPANION), repository)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals(STORED_MEAL_ID, state.editingRecordId)
        assertNotNull(state.importedMeal)
    }

    @Test
    fun saveUndoOfAnEditRestoresTheOldValuesAndTimeThroughTheViewModel() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        val stored = storedMeal()
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()
        viewModel.timeChip.onEarlierClicked(30)
        viewModel.mealForm.onDescriptionChanged("Changed")
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()
        assertEquals("Changed", repository.findActiveById(STORED_MEAL_ID)?.meal?.text)

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val restored = requireNotNull(repository.findActiveById(STORED_MEAL_ID))
        assertEquals(stored.meal, restored.meal)
        assertEquals(stored.eventTime, restored.eventTime)
        assertEquals(2, repository.updated.size)
    }

    @Test
    fun aStorageFailureDuringSaveUndoIsLoggedOnceByTheUseCase() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository), logger = logger)
        viewModel.openMeal(storedMeal(), repository)
        advanceUntilIdle()
        viewModel.mealForm.onDescriptionChanged("Changed")
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()
        repository.updateFailure = IllegalStateException("Porridge 41 g")

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val logged = logger.records.single()
        assertEquals("diary.record_undo_failed", logged.eventCode.value)
        assertFalse(logged.toString().contains("Porridge"))
    }

    @Test
    fun anUnexpectedFailureDuringSaveUndoIsLoggedOnceAsUiRecordUndoFailed() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(meal = repository),
            logger = logger,
            idGenerator = idGenerator,
        )
        viewModel.openMeal(storedMeal(), repository)
        advanceUntilIdle()
        viewModel.mealForm.onDescriptionChanged("Changed")
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()
        repository.updateFailure = IllegalStateException("Porridge 41 g")
        logger.failNextLogWith = IllegalStateException("Porridge 41 g")

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val logged = logger.records.single()
        assertEquals("ui.record_undo_failed", logged.eventCode.value)
        assertEquals(idGenerator.issued.last(), logged.traceId.value)
        assertFalse(logged.error.toString().contains("Porridge"))
    }

    @Test
    fun theTabCannotBeSwitchedWhileAMealIsEdited() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(storedMeal(), repository)
        advanceUntilIdle()

        viewModel.onTabSelected(ComposerTab.GLUCOSE)

        assertEquals(ComposerTab.MEAL, viewModel.state.value.selectedTab)
    }
}
