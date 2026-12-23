package com.ddiary.ui.screen.composer

import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormTogetherTest {
    private val now = epochMs(2026, 12, 14, 12, 30)

    @Test
    fun refreshingForAddedNamesFillsTheRowsAndNoNamesClearThem() = runMealFormTest {
        val repository = FakeMealRepository()
        repository.seed(basket("a", 1, "Oats", "Milk"))
        repository.seed(basket("b", 2, "Oats", "Milk"))
        val viewModel = createComposerViewModel(clock = FakeClock(now), insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()

        viewModel.mealForm.refreshTogether(listOf("Oats"))
        advanceUntilIdle()
        assertEquals(listOf("Milk"), viewModel.state.value.meal.together.map { it.name })

        viewModel.mealForm.refreshTogether(emptyList())
        assertTrue(viewModel.state.value.meal.together.isEmpty())
    }

    @Test
    fun aReadFailureLeavesTheRowsAbsentAndIsLoggedOnce() = runMealFormTest {
        val repository = FakeMealRepository().apply { latestFailure = IllegalStateException("disk") }
        val logger = FakeLogger()
        val viewModel = createComposerViewModel(
            clock = FakeClock(now),
            insulin = InsulinFakes(meal = repository),
            logger = logger,
        )
        viewModel.onOpened()
        advanceUntilIdle()
        logger.records.clear()

        viewModel.mealForm.refreshTogether(listOf("Oats"))
        advanceUntilIdle()

        assertTrue(viewModel.state.value.meal.together.isEmpty())
        assertEquals(listOf("ui.meal_together_failed"), logger.records.map { it.eventCode.value })
    }

    @Test
    fun aTapAddsTheSavedMealsFactorInTheAmountAndTheCarbsTheRowShows() = runMealFormTest {
        val repository = FakeMealRepository()
        for (day in 1..2) {
            val saved = basket("$day", day, "Tea", "Sweet")
            repository.seed(saved.copy(meal = saved.meal.copy(portionFactor = 2.0)))
        }
        val viewModel = createComposerViewModel(clock = FakeClock(now), insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()
        viewModel.addSliceComponent(name = "Tea")
        advanceUntilIdle()
        viewModel.mealForm.refreshTogether(listOf("Tea"))
        advanceUntilIdle()
        val suggestion = viewModel.state.value.meal.together.single()
        val shown = requireNotNull(suggestion.component.carbsGramsPerUnit) * suggestion.component.unitCount
        val before = viewModel.state.value.meal.totalMacros.carbsGrams

        viewModel.mealForm.onTogetherPicked(suggestion)

        val meal = viewModel.state.value.meal
        assertEquals(200.0, meal.components.last().countExact)
        assertEquals(1.0, meal.portionFactor)
        assertEquals(20.0, shown, 1e-9)
        assertEquals(before + shown, meal.totalMacros.carbsGrams, 1e-9)
    }

    private fun basket(id: String, day: Int, vararg names: String) = MealReading(
        id = id,
        meal = MealRecord(
            text = "",
            components = names.map {
                MealComponent(
                    name = it,
                    naturalUnit = NaturalUnit.G,
                    unitCount = 100.0,
                    macrosPerUnit = Macronutrients(carbsGrams = 0.1, proteinGrams = 0.0, fatGrams = 0.0),
                )
            },
        ),
        eventTime = EventTime(now - day * 24 * 3_600_000L, 0),
        externalId = null,
        updatedAtMs = day.toLong(),
    )
}
