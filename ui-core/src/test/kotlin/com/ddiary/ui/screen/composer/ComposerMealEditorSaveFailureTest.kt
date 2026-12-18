package com.ddiary.ui.screen.composer

import com.ddiary.common.Severity
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

class ComposerMealEditorSaveFailureTest {
    @Test
    fun aStorageFailureKeepsTheEditorAndIsLoggedOnceByTheServiceNotTheForm() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = openedEditor(repository, logger, idGenerator)
        repository.updateFailure = IllegalStateException("SECRET-MEAL-TEXT 41 g")
        viewModel.mealForm.onDescriptionChanged("Changed")

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertTrue(state.meal.saveErrorVisible)
        assertFalse(state.meal.isSaving)
        assertEquals("Changed", state.meal.description)
        val record = logger.records.single()
        assertEquals("diary.meal_write_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(idGenerator.issued.single(), record.traceId.value)
        assertFalse(record.toString().contains("SECRET-MEAL-TEXT"))
    }

    @Test
    fun anUnexpectedFailureIsLoggedOnceAsUiMealSaveFailedRedacted() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = openedEditor(repository, logger, idGenerator)
        repository.updateFailure = IllegalStateException("SECRET-MEAL-TEXT 41 g")
        logger.failNextLogWith = IllegalStateException("SECRET-MEAL-TEXT 41 g")
        viewModel.mealForm.onDescriptionChanged("Changed")

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isOpen)
        assertTrue(viewModel.state.value.meal.saveErrorVisible)
        val record = logger.records.single()
        assertEquals("ui.meal_save_failed", record.eventCode.value)
        assertEquals(idGenerator.issued.single(), record.traceId.value)
        assertFalse(assertNotNull(record.error).stackTrace.contains("SECRET-MEAL-TEXT"))
    }

    @Test
    fun aMealDeletedMeanwhileClosesTheEditorWithoutAnErrorOrLog() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val viewModel = openedEditor(repository, logger)
        repository.softDelete(STORED_MEAL_ID, 1L)

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.meal.saveErrorVisible)
        assertTrue(logger.records.isEmpty())
        assertTrue(repository.updated.isEmpty())
    }

    @Test
    fun aDoubleSubmitWritesOnceAndMealActionsAreIgnoredWhileSaving() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = openedEditor(repository, FakeLogger())
        val gate = CompletableDeferred<Unit>()
        repository.updateGate = gate
        viewModel.mealForm.onDescriptionChanged("Edited")

        viewModel.mealForm.onSaveClicked()
        runCurrent()
        viewModel.mealForm.onSaveClicked()
        viewModel.mealForm.onDescriptionChanged("Ignored")
        viewModel.recordActions.onDeleteRequested()
        assertTrue(viewModel.state.value.meal.isSaving)
        assertEquals("Edited", viewModel.state.value.meal.description)
        assertNull(viewModel.state.value.deletePrompt)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repository.updated.size)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun aLateSaveCompletionDoesNotCloseAnotherSession() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = openedEditor(repository, FakeLogger())
        val gate = CompletableDeferred<Unit>()
        repository.updateGate = gate
        viewModel.mealForm.onSaveClicked()
        runCurrent()

        viewModel.onOpened()
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isOpen)
        assertNull(viewModel.state.value.editingRecordId)
    }

    @Test
    fun cancellationAndFatalErrorAreRethrownAndDoNotShowTheSaveError() = runMealFormTest {
        val caught = mutableListOf<Throwable>()
        val scope = CoroutineScope(
            SupervisorJob() + StandardTestDispatcher(testScheduler) +
                CoroutineExceptionHandler { _, throwable -> caught += throwable },
        )
        val cancelled = editorHarness(scope, CancellationException("cancelled"))
        cancelled.controller.onDescriptionChanged("Changed")
        cancelled.controller.onSaveClicked()
        advanceUntilIdle()
        assertTrue(cancelled.logger.records.isEmpty())
        assertFalse(cancelled.meal.saveErrorVisible)
        assertFalse(cancelled.meal.isSaving)
        assertTrue(cancelled.mealRepository.updated.isEmpty())

        val fatal = AssertionError("fatal")
        val fatalHarness = editorHarness(scope, fatal)
        fatalHarness.controller.onDescriptionChanged("Changed")
        fatalHarness.controller.onSaveClicked()
        advanceUntilIdle()
        assertSame(fatal, caught.single())
        assertTrue(fatalHarness.logger.records.isEmpty())
        assertFalse(fatalHarness.meal.saveErrorVisible)
        assertFalse(fatalHarness.meal.isSaving)
        scope.cancel()
    }

    private fun editorHarness(scope: CoroutineScope, failure: Throwable): MealControllerHarness {
        val repository = FakeMealRepository()
        repository.seed(storedMeal())
        repository.updateFailure = failure
        val harness = createMealHarness(scope, mealRepository = repository)
        val meal = harness.controller.prefill(storedMeal())
        harness.store.update { it.copy(editingRecordId = STORED_MEAL_ID, meal = meal) }
        return harness
    }

    private fun TestScope.openedEditor(
        repository: FakeMealRepository,
        logger: FakeLogger,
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
