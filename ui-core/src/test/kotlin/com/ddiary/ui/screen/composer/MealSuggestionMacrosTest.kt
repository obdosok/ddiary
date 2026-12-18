package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class MealSuggestionMacrosTest {
    private val formatter = MealNumberFormatter(Locale.US)

    @Test
    fun aThirtyFiveGramSliceShowsItsPerUnitValuesRoundedOnlyForDisplay() {
        // 12.345 g carbs per 35 g slice is inexact per 100 g; the slice line keeps the per-unit values.
        assertEquals(
            SuggestionMacros.PerUnit(
                unit = NaturalUnit.SLICE,
                grams = "35",
                carbs = "12.3",
                protein = "3.3",
                fat = "1.5",
            ),
            suggestionMacros(historyOats(), formatter),
        )
    }

    @Test
    fun aGramComponentShowsPer100gFromItsPerGramValues() {
        val rice = MealComponent(
            name = "Rice",
            naturalUnit = NaturalUnit.G,
            unitCount = 100.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.28, proteinGrams = 0.027, fatGrams = 0.003),
            gramsPerUnit = 1.0,
            texture = null,
            isDish = false,
            macroSource = MacroSource.LIBRARY,
        )

        assertEquals(
            SuggestionMacros.Per100g(carbs = "28", protein = "2.7", fat = "0.3"),
            suggestionMacros(rice, formatter),
        )
    }
}
