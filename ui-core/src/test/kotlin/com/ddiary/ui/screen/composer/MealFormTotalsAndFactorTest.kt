package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormTotalsAndFactorTest {
    @Test
    fun totalsSumParseableComponentsAndUseDomainKcal() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        val oats = viewModel.addSliceComponent(
            name = "Oats",
            count = "2",
            carbs = "10",
            protein = "2",
            fat = "1",
        )
        val toast = viewModel.addSliceComponent(
            name = "Toast",
            count = "1",
            carbs = "5",
            protein = "1",
            fat = "0",
        )

        val meal = viewModel.state.value.meal
        val total = meal.totalMacros
        assertEquals(25.0, total.carbsGrams, 1e-9)
        assertEquals(5.0, total.proteinGrams, 1e-9)
        assertEquals(2.0, total.fatGrams, 1e-9)
        assertEquals(25.0 * 4 + 5.0 * 4 + 2.0 * 9, total.kcal, 1e-9)
        assertEquals(20.0, requireNotNull(meal.componentCarbs(oats)), 1e-9)
        assertEquals(5.0, requireNotNull(meal.componentCarbs(toast)), 1e-9)
    }

    @Test
    fun unparseableComponentsAreLeftOutOfTotalsAndRowCarbs() = runMealFormTest {
        val valid = mealDraft().copy(key = 1, countText = "2", carbsText = "10", proteinText = "2", fatText = "1")
        val missingMacro = mealDraft().copy(key = 2, countText = "1", carbsText = "10", proteinText = "", fatText = "1")
        val notANumber = mealDraft().copy(
            key = 3,
            countText = "abc",
            carbsText = "10",
            proteinText = "2",
            fatText = "1",
        )
        val meal = MealFormUiState(components = listOf(valid, missingMacro, notANumber))

        val total = meal.totalMacros
        assertEquals(20.0, total.carbsGrams, 1e-9)
        assertEquals(4.0, total.proteinGrams, 1e-9)
        assertEquals(2.0, total.fatGrams, 1e-9)
        assertNull(meal.componentCarbs(2))
        assertNull(meal.componentCarbs(3))
    }

    @Test
    fun portionFactorMultipliesTotalsAndRowCarbs() = runMealFormTest {
        val draft = mealDraft().copy(
            key = 1,
            countText = "2",
            carbsText = "10",
            proteinText = "4",
            fatText = "2",
            gramsPerUnit = 30.0,
        )
        val meal = MealFormUiState(
            components = listOf(draft),
            portionFactor = 1.5,
        )

        val total = meal.totalMacros
        assertEquals(30.0, total.carbsGrams, 1e-9)
        assertEquals(12.0, total.proteinGrams, 1e-9)
        assertEquals(6.0, total.fatGrams, 1e-9)
        assertEquals(30.0 * 4 + 12.0 * 4 + 6.0 * 9, total.kcal, 1e-9)
        assertEquals(30.0, requireNotNull(meal.componentCarbs(1)), 1e-9)
    }

    @Test
    fun savingCarriesPortionFactorAndDurationFromState() = runMealFormTest {
        val draft = mealDraft().copy(
            unit = NaturalUnit.SLICE,
            countText = "2",
            carbsText = "10",
            proteinText = "4",
            fatText = "2",
        )
        val meal = MealFormUiState(
            description = "Breakfast",
            components = listOf(draft),
            portionFactor = 1.5,
            duration = MealDuration.ABOUT_30,
        )
        val harness = createMealHarness(scope = this, meal = meal)

        harness.controller.onSaveClicked()
        advanceUntilIdle()

        val saved = harness.mealRepository.inserted.single()
        assertEquals(1.5, saved.meal.portionFactor)
        assertEquals(MealDuration.ABOUT_30, saved.meal.duration)
        assertEquals(30.0, saved.meal.totalMacros.carbsGrams, 1e-9)
        assertEquals(222.0, requireNotNull(saved.meal.kcal), 1e-9)
    }

    @Test
    fun aConvertedExactValueDrivesTotalsNotTheDisplayRoundedText() = runMealFormTest {
        val draft = mealDraft().copy(
            key = 1,
            unit = NaturalUnit.SLICE,
            countText = "1",
            countExact = 1.0,
            carbsText = "1",
            carbsExact = 1.0,
            proteinText = "0",
            proteinExact = 0.0,
            fatText = "0",
            fatExact = 0.0,
            gramsPerUnit = 3.0,
        )
        val harness = createMealHarness(scope = this, meal = MealFormUiState(components = listOf(draft)))

        harness.controller.onUnitSelected(1, "g")

        val grams = harness.meal.components.single()
        assertEquals("0.3", grams.carbsText)
        assertEquals(1.0 / 3.0, requireNotNull(grams.carbsExact), 1e-12)
        assertEquals(1.0, harness.meal.totalMacros.carbsGrams, 1e-12)
        assertTrue(harness.meal.totalMacros.kcal == 4.0)

        harness.controller.onComponentCarbsChanged(1, grams.carbsText)
        assertEquals(1.0 / 3.0, requireNotNull(harness.meal.components.single().carbsExact), 1e-12)
    }
}
