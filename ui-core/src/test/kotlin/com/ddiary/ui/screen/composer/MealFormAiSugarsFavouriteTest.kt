package com.ddiary.ui.screen.composer

import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.advanceUntilIdle

// T05.21: an AI component with a sugars share keeps it through pin and pick.
class MealFormAiSugarsFavouriteTest {
    private val dates = MealComponent(
        name = "Dates",
        naturalUnit = NaturalUnit.PIECE,
        unitCount = 4.0,
        macrosPerUnit = Macronutrients(carbsGrams = 6.0, proteinGrams = 0.1, fatGrams = 0.0),
        gramsPerUnit = 8.0,
        macroSource = MacroSource.LLM,
        sugarsShare = 0.9,
    )

    @Test
    fun aPickedAiFavouriteKeepsItsShare() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(Favourite(FavouriteKind.COMPONENT, "Dates", listOf(dates), 1.0, 1L))
        harness.controller.onOpened()
        advanceUntilIdle()

        harness.controller.onQuickMealPicked(harness.meal.quick.single())

        assertEquals(0.9, harness.meal.components.single().toMealComponentOrNull()?.sugarsShare)
    }

    @Test
    fun pinningAnAiComponentStoresItsShare() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(Favourite(FavouriteKind.COMPONENT, "Other", listOf(dates), 1.0, 1L))
        harness.controller.onOpened()
        advanceUntilIdle()
        harness.controller.onQuickMealPicked(harness.meal.quick.single())
        harness.controller.onComponentNameChanged(harness.meal.components.single().key, "Dates 2")

        harness.controller.onFavouriteToggled(harness.meal.components.single().key)
        advanceUntilIdle()

        assertEquals(0.9, harness.favouriteRepository.saved.single().components.single().sugarsShare)
    }
}
