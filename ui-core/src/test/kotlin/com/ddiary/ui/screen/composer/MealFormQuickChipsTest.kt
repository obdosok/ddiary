package com.ddiary.ui.screen.composer

import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormQuickChipsTest {
    private val now = epochMs(2026, 12, 14, 12, 30)

    @Test
    fun theRecentBlockHoldsTheThreeNewestMealsThatAreNotShownAsChipsAndStaysAbsentWithoutMeals() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = opened(repository)
        assertTrue(viewModel.state.value.meal.recent.isEmpty())

        (1..5).forEach { repository.seed(meal("m$it", "Meal $it", now - it * HOUR)) }
        repository.seed(meal("dup", "meal 1", now - 9 * HOUR))
        advanceUntilIdle()

        assertEquals(listOf("Meal 1", "Meal 2"), viewModel.state.value.meal.quick.map { it.name })
        assertEquals(listOf("m3", "m4", "m5"), viewModel.state.value.meal.recent.map { it.id })
    }

    @Test
    fun theChipsRankPastMealsEatenAroundThisTimeOfDay() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = opened(repository)

        repository.seed(meal("near", "Lunch", now - 24 * HOUR + HOUR))
        repository.seed(meal("far", "Dinner", now - 24 * HOUR + 6 * HOUR))
        advanceUntilIdle()

        assertEquals(listOf("Lunch"), viewModel.state.value.meal.quick.map { it.name })
    }

    @Test
    fun aRecentTapRepeatsThatMealIntoTheEmptyFormKeepingTheChosenTime() = runMealFormTest {
        val repository = FakeMealRepository().apply { seed(storedMeal(time = EventTime(now - 5 * HOUR, 0))) }
        val viewModel = opened(repository)
        viewModel.timeChip.onEarlierClicked(10)
        val chosen = viewModel.state.value.time.selected

        viewModel.mealForm.onRecentPicked(viewModel.state.value.meal.recent.single())

        val meal = viewModel.state.value.meal
        assertEquals("Porridge", meal.description)
        assertEquals(1.5, meal.portionFactor)
        assertEquals(storedMeal().meal.duration, meal.duration)
        assertEquals(1, meal.components.size)
        assertEquals(chosen, viewModel.state.value.time.selected)
        assertNull(viewModel.state.value.editingRecordId)
        assertTrue(meal.differsFromOpening())
    }

    @Test
    fun aRecentTapOnAFormWithComponentsAppendsAndKeepsTheFormValues() = runMealFormTest {
        val repository = FakeMealRepository().apply { seed(storedMeal(time = EventTime(now - 5 * HOUR, 0))) }
        val viewModel = opened(repository)
        viewModel.mealForm.onComponentAdded("Rice")
        viewModel.mealForm.onComponentCollapsed()

        viewModel.mealForm.onRecentPicked(viewModel.state.value.meal.recent.single())

        val meal = viewModel.state.value.meal
        assertEquals(2, meal.components.size)
        assertEquals("Rice", meal.components.first().nameText)
        assertEquals("", meal.description)
        assertEquals(1.0, meal.portionFactor)
    }

    @Test
    fun aTapOnAnImportedMealLeavesUnreportedMacrosEmptyAndSaveLogsOnlyAfterTheyAreTyped() = runMealFormTest {
        val repository = FakeMealRepository().apply { seed(importedMeal(carbs = 30.0, protein = null, fat = null)) }
        val viewModel = opened(repository)

        viewModel.mealForm.onQuickMealPicked(viewModel.state.value.meal.quick.single())
        val key = viewModel.state.value.meal.components.single().key
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()
        assertTrue(repository.inserted.isEmpty())

        viewModel.mealForm.onComponentProteinChanged(key, "4")
        viewModel.mealForm.onComponentFatChanged(key, "2")
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertEquals(1, repository.inserted.size)
        assertEquals(4.0, repository.inserted.single().meal.components.single().macrosPerUnit.proteinGrams)
    }

    @Test
    fun theEditorNeverObservesRecentOrQuickMeals() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.openMeal(storedMeal(), repository)
        advanceUntilIdle()
        repository.seed(meal("other", "Other", now))
        advanceUntilIdle()

        assertTrue(viewModel.state.value.meal.recent.isEmpty())
        assertTrue(viewModel.state.value.meal.quick.isEmpty())
    }

    @Test
    fun closingTheSheetStopsTheObservation() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = opened(repository)
        repository.seed(meal("a", "A", now - 24 * HOUR))
        advanceUntilIdle()
        viewModel.onDismissRequested()
        advanceUntilIdle()

        repository.seed(meal("b", "B", now - 24 * HOUR))
        advanceUntilIdle()

        assertEquals(listOf("A"), viewModel.state.value.meal.quick.map { it.name })
        assertTrue(viewModel.state.value.meal.recent.isEmpty())
    }

    @Test
    fun aReadFailureLeavesTheBlocksAbsentAndIsLoggedOnce() = runMealFormTest {
        val repository = FakeMealRepository().apply { latestFailure = IllegalStateException("disk") }
        val logger = FakeLogger()
        val viewModel = opened(repository, logger)

        assertTrue(viewModel.state.value.meal.recent.isEmpty())
        assertTrue(viewModel.state.value.meal.quick.isEmpty())
        assertEquals(listOf("ui.meal_quick_failed"), logger.records.map { it.eventCode.value })
    }

    private fun TestScope.opened(repository: FakeMealRepository, logger: FakeLogger = FakeLogger()): ComposerViewModel {
        val viewModel = createComposerViewModel(
            clock = FakeClock(now),
            insulin = InsulinFakes(meal = repository),
            logger = logger,
        )
        viewModel.onOpened()
        advanceUntilIdle()
        return viewModel
    }

    private fun meal(id: String, text: String, at: Long): MealReading =
        storedMeal(text = text, time = EventTime(at, 0)).copy(id = id)

    private companion object {
        const val HOUR = 3_600_000L
    }
}
