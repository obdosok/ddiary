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
