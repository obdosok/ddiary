package com.ddiary.ui.screen.composer

import com.ddiary.common.Severity
import com.ddiary.diary.HistoryRecord
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

class ComposerMealDeleteTest {
    @Test
    fun theMealPromptCarriesTheWholeGramCarbsTimeAndSource() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        val carbsComponent = thirdsComponent().copy(
            unitCount = 3.0,
            macrosPerUnit = Macronutrients(carbsGrams = 10.0, proteinGrams = 3.25, fatGrams = 1.5),
        )
        viewModel.openMeal(storedMeal(components = listOf(carbsComponent)), repository)
        advanceUntilIdle()

        viewModel.recordActions.onDeleteRequested()

        val prompt = assertIs<DeleteRecordPrompt.Meal>(viewModel.state.value.deletePrompt)
        assertEquals("45", prompt.carbsText)
        assertEquals(SourceId.MANUAL, prompt.source)
        assertTrue(prompt.timeText.isNotEmpty())
        viewModel.recordActions.onDeleteDismissed()
        assertNull(viewModel.state.value.deletePrompt)
        assertTrue(repository.softDeleted.isEmpty())
    }

    @Test
    fun confirmingSoftDeletesClosesTheEditorAndEmitsDeleted() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = openedEditor(repository)
        val effects = mutableListOf<ComposerUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }

        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        assertEquals(listOf(STORED_MEAL_ID), repository.softDeleted)
        assertNull(repository.findActiveById(STORED_MEAL_ID))
        assertFalse(viewModel.state.value.isOpen)
        assertEquals(listOf<ComposerUiEffect>(ComposerUiEffect.Deleted), effects)
    }

    @Test
    fun undoAfterDeleteRestoresTheMealOnce() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = openedEditor(repository)
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        viewModel.recordActions.onUndo()
        advanceUntilIdle()
        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertNotNull(repository.findActiveById(STORED_MEAL_ID))
    }

    @Test
    fun aStorageFailureKeepsTheEditorShowsTheErrorAndIsLoggedOnceByTheUseCase() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val viewModel = openedEditor(repository, logger)
        repository.softDeleteFailure = IllegalStateException("Porridge 41 g")

        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertTrue(state.deleteErrorVisible)
        assertFalse(state.isDeleting)
        assertNotNull(repository.findActiveById(STORED_MEAL_ID))
        val logged = logger.records.single()
        assertEquals("diary.record_delete_failed", logged.eventCode.value)
        assertEquals(Severity.ERROR, logged.severity)
        assertFalse(logged.toString().contains("Porridge"))
    }

    @Test
    fun anUnexpectedFailureIsLoggedOnceAsUiRecordDeleteFailed() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = openedEditor(repository, logger, idGenerator)
        repository.softDeleteFailure = IllegalStateException("Porridge 41 g")
        logger.failNextLogWith = IllegalStateException("Porridge 41 g")

        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.deleteErrorVisible)
        val logged = logger.records.single()
        assertEquals("ui.record_delete_failed", logged.eventCode.value)
        assertEquals(idGenerator.issued.last(), logged.traceId.value)
    }

    @Test
    fun aFailedRestoreIsLoggedOnceByTheUseCase() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val viewModel = openedEditor(repository, logger)
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()
        repository.restoreFailure = IllegalStateException("Porridge 41 g")

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals("diary.record_restore_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun anUnexpectedRestoreFailureIsLoggedOnceAsUiRecordRestoreFailed() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val viewModel = openedEditor(repository, logger)
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()
        repository.restoreFailure = IllegalStateException("Porridge 41 g")
        logger.failNextLogWith = IllegalStateException("Porridge 41 g")

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals("ui.record_restore_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun deletingAMealThatIsAlreadyGoneClosesTheEditorWithoutAnError() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val viewModel = openedEditor(repository, logger)
        viewModel.recordActions.onDeleteRequested()
        repository.softDelete(STORED_MEAL_ID, 1L)

        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.deleteErrorVisible)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun aSecondConfirmWhileDeletingAndSaveWhileDeletingAreIgnored() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = openedEditor(repository)
        val gate = CompletableDeferred<Unit>()
        repository.softDeleteGate = gate
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        runCurrent()
        assertTrue(viewModel.state.value.isDeleting)

        viewModel.recordActions.onDeleteConfirmed()
        viewModel.recordActions.onDeleteRequested()
        viewModel.mealForm.onSaveClicked()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(STORED_MEAL_ID), repository.softDeleted)
        assertTrue(repository.updated.isEmpty())
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun deleteOfAnImportedMealWithoutCarbsNamesTheMealAndTheCompanionSourceNeverZero() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()
        viewModel.recordActions.onEditorOpened(
            HistoryRecord.Meal(
                storedMeal(components = emptyList(), source = SourceId.LOCAL_COMPANION),
            ),
        )

        viewModel.recordActions.onDeleteRequested()

        val prompt = assertIs<DeleteRecordPrompt.Meal>(viewModel.state.value.deletePrompt)
        assertNull(prompt.carbsText)
        assertEquals(SourceId.LOCAL_COMPANION, prompt.source)
    }

    private fun TestScope.openedEditor(
        repository: FakeMealRepository,
        logger: FakeLogger = FakeLogger(),
        idGenerator: FakeIdGenerator = FakeIdGenerator(),
    ): ComposerViewModel {
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(meal = repository),
            logger = logger,
            idGenerator = idGenerator,
        )
        viewModel.openMeal(storedMeal(), repository)
        advanceUntilIdle()
        return viewModel
    }
}
