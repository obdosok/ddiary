package com.ddiary.ui.screen.composer

import com.ddiary.diary.RepeatComponent
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// The form has no sugars-share input (T08.29 PR B1): the value only passes through,
// so a meal edited or re-saved keeps it.
class MealDraftSugarsShareTest {
    private val formatter = MealNumberFormatter(Locale.US)

    @Test
    fun aStoredOrLibraryComponentKeepsItsSugarsShareThroughTheForm() {
        val component = MealComponent(
            name = "Date",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 6.0, proteinGrams = 0.1, fatGrams = 0.0),
            gramsPerUnit = 8.0,
            macroSource = MacroSource.LIBRARY,
            sugarsShare = 0.95,
        )

        assertEquals(0.95, component.toDraft(key = 1, formatter = formatter).toMealComponentOrNull()?.sugarsShare)
    }

    @Test
    fun aRepeatedComponentKeepsItsSugarsShareThroughTheForm() {
        val repeated = RepeatComponent(
            name = "Apple",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 1.0,
            carbsGramsPerUnit = 25.0,
            proteinGramsPerUnit = 0.5,
            fatGramsPerUnit = 0.3,
            gramsPerUnit = 182.0,
            texture = null,
            isDish = false,
            macroSource = MacroSource.HISTORY,
            sugarsShare = 0.75,
        )

        assertEquals(0.75, repeated.toDraft(key = 1, formatter = formatter).toMealComponentOrNull()?.sugarsShare)
    }

    @Test
    fun aTypedComponentHasNoSugarsShare() {
        val typed = MealComponentDraft(
            key = 1,
            nameText = "Kefir",
            countText = "200",
            carbsText = "0.04",
            proteinText = "0.03",
            fatText = "0.01",
        )

        assertNull(typed.toMealComponentOrNull()?.sugarsShare)
        assertEquals("Kefir", typed.toMealComponentOrNull()?.name)
    }
}
