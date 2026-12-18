package com.ddiary.ui.screen.composer

import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealDuration
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

/** Title-only meals in Repeat, search, favourites and the editor (T04.41, D186). */
class MealTitleOnlyTest {
    private val now = epochMs(2026, 12, 14, 12, 30)

    @Test
    fun aRepeatRowTapOfATitleOnlyMealFillsTheFieldAndLeavesTheNameUnchanged() = runMealFormTest {
        val repository = FakeMealRepository().apply {
            seed(storedMeal(text = "Mystery stew", components = emptyList(), time = EventTime(now - HOUR, 0)))
        }
        val viewModel = opened(repository)
        val row = viewModel.state.value.meal.quick.single()
        assertEquals(null, row.carbsGrams)

        viewModel.mealForm.onQuickMealPicked(row)
        advanceUntilIdle()

        val meal = viewModel.state.value.meal
        assertEquals("Mystery stew", meal.search.query)
        assertTrue(meal.search.active)
        assertEquals("", meal.description)
        assertTrue(meal.components.isEmpty())
        assertEquals(listOf("mystery stew"), repository.searchedMeals.takeLast(1))
    }

    @Test
    fun aRepeatRowTapOfACarblessImportedMealFillsTheFieldAndKeepsAnExistingName() = runMealFormTest {
        val repository = FakeMealRepository().apply {
            seed(importedMeal(text = "Imported soup", carbs = null, time = EventTime(now - HOUR, 0)))
        }
        val viewModel = opened(repository)
        viewModel.mealForm.onDescriptionChanged("My name")

        viewModel.mealForm.onQuickMealPicked(viewModel.state.value.meal.quick.single())
        advanceUntilIdle()

        val meal = viewModel.state.value.meal
        assertEquals("Imported soup", meal.search.query)
        assertEquals("My name", meal.description)
        assertTrue(meal.components.isEmpty())
    }

    @Test
    fun aSearchPickOfATitleOnlyMealFillsTheFieldAndLeavesDescriptionUnchanged() = runMealFormTest {
        val repository = FakeMealRepository().apply {
            seed(storedMeal(text = "Mystery stew", components = emptyList()))
        }
        val viewModel = opened(repository)
        viewModel.mealForm.onSearchChanged("mystery")
        advanceUntilIdle()
        val found = viewModel.state.value.meal.search.meals.single()
        assertTrue(found.components.isEmpty())

        viewModel.mealForm.onSearchMealPicked(found)
        advanceUntilIdle()

        val meal = viewModel.state.value.meal
        assertEquals("Mystery stew", meal.search.query)
        assertEquals("", meal.description)
        assertTrue(meal.components.isEmpty())
    }

    @Test
    fun repeatMealOfATitleOnlyMealPutsTheTitleIntoTheFieldNotIntoAHiddenName() = runMealFormTest {
        val repository = FakeMealRepository().apply {
            seed(storedMeal(text = "Mystery stew", components = emptyList()))
        }
        val viewModel = createComposerViewModel(clock = FakeClock(now), insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(storedMeal(text = "Mystery stew", components = emptyList()), repository)
        advanceUntilIdle()

        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(null, state.editingRecordId)
        assertEquals("Mystery stew", state.meal.search.query)
        assertEquals("", state.meal.description)
        assertTrue(state.meal.components.isEmpty())
    }

    @Test
    fun repeatMealOfACarblessImportedMealPutsTheTitleIntoTheField() = runMealFormTest {
        val imported = importedMeal(text = "Imported soup", carbs = null)
        val repository = FakeMealRepository().apply { seed(imported) }
        val viewModel = createComposerViewModel(clock = FakeClock(now), insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(imported, repository)
        advanceUntilIdle()

        viewModel.repeatMeal.onRequested()
        advanceUntilIdle()

        assertEquals("Imported soup", viewModel.state.value.meal.search.query)
        assertEquals("", viewModel.state.value.meal.description)
    }

    @Test
    fun theEditorSaveOfATitleOnlyMealWritesThroughEditAndKeepsTimeFactorAndDuration() = runMealFormTest {
        val repository = FakeMealRepository()
        val stored = storedMeal(text = "Mystery stew", components = emptyList(), portionFactor = 1.5)
        repository.seed(stored)
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()
        viewModel.mealForm.onSearchChanged("Mystery stew with bread")
        viewModel.timeChip.onEarlierClicked(10)
        val chosen = viewModel.state.value.time.selected
        viewModel.mealForm.onPortionFactorChanged(2.0)
        viewModel.mealForm.onDurationSelected(MealDuration.ABOUT_30)

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val saved = repository.updated.single()
        assertEquals(stored.id, saved.id)
        assertEquals("Mystery stew with bread", saved.meal.text)
        assertTrue(saved.meal.components.isEmpty())
        assertEquals(2.0, saved.meal.portionFactor)
        assertEquals(MealDuration.ABOUT_30, saved.meal.duration)
        assertEquals(chosen, saved.eventTime)
        assertTrue(repository.inserted.isEmpty())
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun theEditorSaveOfAnUntouchedTitleOnlyMealClosesWithoutWriting() = runMealFormTest {
        val repository = FakeMealRepository()
        val stored = storedMeal(text = "Mystery stew", components = emptyList())
        repository.seed(stored)
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertTrue(repository.updated.isEmpty())
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun saveOfANewFormWithATypedTitleAndNoComponentsSavesATitleOnlyMeal() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()
        viewModel.mealForm.onSearchChanged("  beet soup ")

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val saved = repository.inserted.single().meal
        assertEquals("beet soup", saved.text)
        assertTrue(saved.components.isEmpty())
        assertFalse(viewModel.state.value.meal.noComponentsError)
    }

    @Test
    fun aBlankFieldWithNoComponentsStillShowsTheNoComponentsError() = runMealFormTest {
        val repository = FakeMealRepository()
        val stored = storedMeal(text = "Mystery stew", components = emptyList())
        repository.seed(stored)
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()
        viewModel.mealForm.onSearchChanged("  ")

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.meal.noComponentsError)
        assertTrue(repository.updated.isEmpty())
    }

    @Test
    fun aRetypedTitleThenAFoodPickKeepsTheFieldTextAsTheName() = runMealFormTest {
        val repository = FakeMealRepository()
        val stored = storedMeal(text = "Mystery stew", components = emptyList())
        repository.seed(stored)
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()
        viewModel.mealForm.onSearchChanged("Bean stew")
        advanceUntilIdle()

        viewModel.mealForm.onSearchComponentPicked(thirdsComponent())
        advanceUntilIdle()

        val meal = viewModel.state.value.meal
        assertEquals("Bean stew", meal.description)
        assertEquals(1, meal.components.size)
    }

    @Test
    fun theWholeMealFavouriteChipIsHiddenForAMealWithNoComponents() = runMealFormTest {
        val repository = FakeMealRepository()
        val titleOnly = storedMeal(text = "Mystery stew", components = emptyList())
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(titleOnly, repository)
        advanceUntilIdle()
        assertEquals(null, viewModel.state.value.meal.mealFavouriteName())

        viewModel.openMeal(storedMeal(), repository)
        advanceUntilIdle()
        assertEquals("Porridge", viewModel.state.value.meal.mealFavouriteName())
    }

    @Test
    fun aStorageFailureOfTheTitleOnlyEditorSaveIsLoggedOnceByTheService() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val stored = storedMeal(text = "Mystery stew", components = emptyList())
        repository.seed(stored)
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(meal = repository),
            logger = logger,
            idGenerator = idGenerator,
        )
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()
        repository.updateFailure = IllegalStateException("disk")
        viewModel.mealForm.onSearchChanged("Changed")

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isOpen)
        assertTrue(viewModel.state.value.meal.saveErrorVisible)
        assertEquals(listOf("diary.meal_write_failed"), logger.records.map { it.eventCode.value })
    }

    @Test
    fun anUnexpectedFailureOfTheTitleOnlyEditorSaveIsLoggedOnceByTheForm() = runMealFormTest {
        val repository = FakeMealRepository()
        val logger = FakeLogger()
        val stored = storedMeal(text = "Mystery stew", components = emptyList())
        repository.seed(stored)
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository), logger = logger)
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()
        repository.updateFailure = IllegalStateException("disk")
        logger.failNextLogWith = IllegalStateException("log failed")
        viewModel.mealForm.onSearchChanged("Changed")

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertEquals(listOf("ui.meal_save_failed"), logger.records.map { it.eventCode.value })
        assertTrue(viewModel.state.value.meal.saveErrorVisible)
    }

    @Test
    fun cancellationAndFatalErrorOfTheTitleOnlyEditorSaveAreRethrownUnlogged() = runMealFormTest {
        val caught = mutableListOf<Throwable>()
        val scope = CoroutineScope(
            SupervisorJob() + StandardTestDispatcher(testScheduler) +
                CoroutineExceptionHandler { _, throwable -> caught += throwable },
        )
        listOf<Throwable>(CancellationException("cancelled"), AssertionError("fatal")).forEach { failure ->
            val repository = FakeMealRepository()
            val stored = storedMeal(text = "Mystery stew", components = emptyList())
            repository.seed(stored)
            repository.updateFailure = failure
            val harness = createMealHarness(scope, mealRepository = repository)
            val meal = harness.controller.prefill(stored)
            harness.store.update { it.copy(editingRecordId = STORED_MEAL_ID, meal = meal) }
            harness.controller.onSearchChanged("Changed")

            harness.controller.onSaveClicked()
            advanceUntilIdle()

            assertTrue(harness.logger.records.isEmpty())
            assertFalse(harness.meal.saveErrorVisible)
            assertFalse(harness.meal.isSaving)
            if (failure is AssertionError) assertSame(failure, caught.last())
        }
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    private fun TestScope.opened(repository: FakeMealRepository): ComposerViewModel {
        val viewModel = createComposerViewModel(clock = FakeClock(now), insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()
        advanceUntilIdle()
        return viewModel
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}
