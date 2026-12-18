package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormStartingBasisTest {
    private fun TestScope.harness() = createMealHarness(this)
        .also { it.controller.onOpened(showFavourites = false) }

    private fun MealControllerHarness.pick(unit: NaturalUnit, gramsPerUnit: Double?) {
        val component = historyOats().copy(
            naturalUnit = unit,
            gramsPerUnit = gramsPerUnit,
            macrosPerUnit = Macronutrients(carbsGrams = 0.6, proteinGrams = 0.1, fatGrams = 0.05),
        )
        mealRepository.seed(pastMeal().let { it.copy(meal = it.meal.copy(components = listOf(component))) })
        controller.onComponentSearchOpened()
    }

    @Test
    fun aNewGramComponentStartsOnPer100g() = runMealFormTest {
        val h = harness()

        h.controller.onComponentAdded("Rice")

        val draft = h.meal.components.single()
        assertEquals(NaturalUnit.G, draft.unit)
        assertTrue(draft.per100g)
    }

    @Test
    fun aPickedGramComponentShowsPer100gAndKeepsTheStoredPerUnitValues() = runMealFormTest {
        val h = harness()
        h.pick(NaturalUnit.G, gramsPerUnit = null)
        advanceUntilIdle()

        h.controller.onComponentSearchPicked(h.meal.componentSearch.results.single())

        val draft = h.meal.components.single()
        assertTrue(draft.per100g)
        assertEquals("60", draft.carbsText)
        assertEquals(0.6, draft.carbsExact)
        assertEquals(0.6, requireNotNull(draft.toMealComponentOrNull()).macrosPerUnit.carbsGrams)
    }

    @Test
    fun aPickedCountedUnitStartsPerOneUnit() = runMealFormTest {
        val h = harness()
        h.pick(NaturalUnit.SLICE, gramsPerUnit = 30.0)
        advanceUntilIdle()

        h.controller.onComponentSearchPicked(h.meal.componentSearch.results.single())

        val draft = h.meal.components.single()
        assertFalse(draft.per100g)
        assertEquals("0.6", draft.carbsText)
    }
}
