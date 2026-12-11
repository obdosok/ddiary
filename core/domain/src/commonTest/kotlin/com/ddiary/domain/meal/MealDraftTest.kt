package com.ddiary.domain.meal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MealDraftTest {

    @Test
    fun allowsEmptyDraftUnderConstructionWithZeroMacros() {
        val draft = MealDraft(components = emptyList())

        assertNull(draft.name)
        assertEquals("", draft.notes)
        assertEquals(Macronutrients(carbsGrams = 0.0, proteinGrams = 0.0, fatGrams = 0.0), draft.totalMacros)
        assertEquals(0.0, draft.totalMacros.kcal)
    }

    @Test
    fun sumsCompositeComponentMacrosAndComputesDeterministicKcal() {
        val eggs = MealComponent(
            name = "Fried egg",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.5, proteinGrams = 6.0, fatGrams = 7.0),
            totalGrams = 100.0,
        )
        val bread = MealComponent(
            name = "Toast",
            naturalUnit = NaturalUnit.SLICE,
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
            totalGrams = 60.0,
        )
        val beans = MealComponent(
            name = "Baked beans",
            naturalUnit = NaturalUnit.G,
            unitCount = 100.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.14, proteinGrams = 0.05, fatGrams = 0.01),
            totalGrams = 100.0,
        )
        val breakfast = MealDraft(
            name = "Breakfast",
            components = listOf(eggs, bread, beans),
            notes = "Homemade",
        )

        // carbs = 1 + 30 + 14 = 45; protein = 12 + 6 + 5 = 23; fat = 14 + 2 + 1 = 17
        assertEquals(45.0, breakfast.totalMacros.carbsGrams, 1e-9)
        assertEquals(23.0, breakfast.totalMacros.proteinGrams, 1e-9)
        assertEquals(17.0, breakfast.totalMacros.fatGrams, 1e-9)
        // kcal = 45*4 + 23*4 + 17*9 = 180 + 92 + 153 = 425
        assertEquals(425.0, breakfast.totalMacros.kcal, 1e-9)
    }

    @Test
    fun scalesAllComponentsProportionallyAndPreservesMetadata() {
        val rice = MealComponent(
            name = "Cooked rice",
            naturalUnit = NaturalUnit.G,
            unitCount = 150.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.28, proteinGrams = 0.02, fatGrams = 0.0),
            totalGrams = 150.0,
        )
        val chicken = MealComponent(
            name = "Grilled chicken",
            naturalUnit = NaturalUnit.G,
            unitCount = 100.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.0, proteinGrams = 0.30, fatGrams = 0.04),
            totalGrams = 100.0,
        )
        val lunch = MealDraft(name = "Lunch bowl", components = listOf(rice, chicken), notes = "No sauce")

        val half = lunch.scale(0.5)

        assertEquals("Lunch bowl", half.name)
        assertEquals("No sauce", half.notes)
        assertEquals(2, half.components.size)
        assertEquals(75.0, half.components[0].unitCount, 1e-9)
        assertEquals(75.0, requireNotNull(half.components[0].totalGrams), 1e-9)
        assertEquals(50.0, half.components[1].unitCount, 1e-9)
        assertEquals(50.0, requireNotNull(half.components[1].totalGrams), 1e-9)
        // carbs = 21, protein = 1.5 + 15 = 16.5, fat = 2.0
        assertEquals(21.0, half.totalMacros.carbsGrams, 1e-9)
        assertEquals(16.5, half.totalMacros.proteinGrams, 1e-9)
        assertEquals(2.0, half.totalMacros.fatGrams, 1e-9)
        // kcal = 21*4 + 16.5*4 + 2*9 = 84 + 66 + 18 = 168
        assertEquals(168.0, half.totalMacros.kcal, 1e-9)
    }

    @Test
    fun rejectsNonPositiveOrNonFiniteScaleFactorEvenWhenEmpty() {
        val emptyDraft = MealDraft(components = emptyList())

        assertFailsWith<IllegalArgumentException> { emptyDraft.scale(0.0) }
        assertFailsWith<IllegalArgumentException> { emptyDraft.scale(-0.5) }
        assertFailsWith<IllegalArgumentException> { emptyDraft.scale(Double.NaN) }
        assertFailsWith<IllegalArgumentException> { emptyDraft.scale(Double.POSITIVE_INFINITY) }
    }
}
