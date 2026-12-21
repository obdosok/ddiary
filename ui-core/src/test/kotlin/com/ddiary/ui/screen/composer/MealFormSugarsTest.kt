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
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

// T04.60: the sugars field of the component sheet; it saves as sugarsShare = sugars / carbs.
class MealFormSugarsTest {
    private val formatter = MealNumberFormatter(Locale.US)

    private fun TestScope.harness(draft: MealComponentDraft) =
        createMealHarness(scope = this, meal = MealFormUiState(components = listOf(draft)))

    private fun slice(carbs: String, sugars: String = "") = mealDraft().copy(
        carbsText = carbs,
        sugarsText = sugars,
    )

    private fun library(share: Double?) = MealComponent(
        name = "Date",
        naturalUnit = NaturalUnit.PIECE,
        unitCount = 2.0,
        macrosPerUnit = Macronutrients(carbsGrams = 6.0, proteinGrams = 0.1, fatGrams = 0.0),
        gramsPerUnit = 8.0,
        macroSource = MacroSource.LIBRARY,
        sugarsShare = share,
    )

    @Test
    fun aPickWithAShareFillsTheFieldWithShareTimesCarbs() {
        val draft = library(0.95).toDraft(key = 1, formatter = formatter)

        assertEquals("5.7", draft.sugarsText)
        assertEquals(0.95, draft.toMealComponentOrNull()?.sugarsShare)
    }

    @Test
    fun aPickWithoutAShareLeavesTheFieldEmptyAndTheShareUnknown() {
        val draft = library(null).toDraft(key = 1, formatter = formatter)

        assertEquals("", draft.sugarsText)
        assertNull(draft.toMealComponentOrNull()?.sugarsShare)
    }

    @Test
    fun aRepeatedComponentFillsTheField() {
        val repeated = RepeatComponent(
            name = "Apple",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 1.0,
            carbsGramsPerUnit = 20.0,
            proteinGramsPerUnit = 0.5,
            fatGramsPerUnit = 0.3,
            gramsPerUnit = 182.0,
            texture = null,
            isDish = false,
            macroSource = MacroSource.HISTORY,
            sugarsShare = 0.75,
        )

        assertEquals("15", repeated.toDraft(key = 1, formatter = formatter).sugarsText)
    }

    @Test
    fun aShareWithoutCarbsLeavesTheFieldEmpty() {
        val repeated = RepeatComponent(
            name = "Apple",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 1.0,
            carbsGramsPerUnit = null,
            proteinGramsPerUnit = 0.5,
            fatGramsPerUnit = 0.3,
            gramsPerUnit = 182.0,
            texture = null,
            isDish = false,
            macroSource = MacroSource.HISTORY,
            sugarsShare = 0.75,
        )

        assertEquals("", repeated.toDraft(key = 1, formatter = formatter).sugarsText)
    }

    @Test
    fun typedSugarsAreSavedAsAShareOfCarbs() = runMealFormTest {
        val h = harness(slice(carbs = "10"))

        h.controller.onComponentSugarsChanged(1, "4")

        assertEquals(0.4, requireNotNull(h.meal.components.single().toMealComponentOrNull()).sugarsShare)
    }

    @Test
    fun anEmptyFieldStaysUnknown() = runMealFormTest {
        val h = harness(slice(carbs = "10", sugars = "4"))

        h.controller.onComponentSugarsChanged(1, "")

        val draft = h.meal.components.single()
        assertNull(draft.toMealComponentOrNull()?.sugarsShare)
        assertNull(draft.validationErrors().sugars)
    }

    @Test
    fun sugarsAboveCarbsAreAnErrorAndNothingIsSaved() = runMealFormTest {
        val draft = slice(carbs = "10", sugars = "10.5")
        val h = harness(draft)

        assertEquals(MealValidationError.SugarsAboveCarbs, draft.validationErrors().sugars)
        assertTrue(draft.validationErrors().hasErrors)
        assertNull(draft.toMealComponentOrNull())
        h.controller.onSaveClicked()
        advanceUntilIdle()
        assertTrue(h.mealRepository.inserted.isEmpty())
        assertEquals(MealValidationError.SugarsAboveCarbs, h.meal.errors.getValue(1).sugars)
    }

    @Test
    fun editingTheFieldClearsItsError() = runMealFormTest {
        val h = harness(slice(carbs = "10", sugars = "11"))
        h.controller.onSaveClicked()

        h.controller.onComponentSugarsChanged(1, "5")

        assertNull(h.meal.errors[1])
    }

    @Test
    fun sugarsEqualToCarbsAreAllowed() {
        assertEquals(1.0, slice(carbs = "10", sugars = "10").toMealComponentOrNull()?.sugarsShare)
    }

    @Test
    fun notANumberAndNegativeAreErrors() {
        assertEquals(MealValidationError.NotANumber, slice("10", "abc").validationErrors().sugars)
        assertEquals(MealValidationError.Negative, slice("10", "-1").validationErrors().sugars)
    }

    @Test
    fun withCarbsZeroOnlyEmptyOrZeroIsAllowedAndBothAreUnknown() {
        assertEquals(MealValidationError.SugarsAboveCarbs, slice("0", "1").validationErrors().sugars)
        assertNull(slice("0", "0").validationErrors().sugars)
        assertNull(slice("0", "0").toMealComponentOrNull()?.sugarsShare)
        assertNull(slice("0", "").toMealComponentOrNull()?.sugarsShare)
    }

    @Test
    fun aCarbsChangeKeepsTheTypedSugars() = runMealFormTest {
        val h = harness(slice(carbs = "10", sugars = "4"))

        h.controller.onComponentCarbsChanged(1, "20")

        val draft = h.meal.components.single()
        assertEquals("4", draft.sugarsText)
        assertEquals(0.2, requireNotNull(draft.toMealComponentOrNull()).sugarsShare)
    }

    @Test
    fun aBasisSwitchRescalesTheSugarsWithTheOtherMacros() = runMealFormTest {
        val draft = slice(carbs = "1", sugars = "0.6").copy(gramsPerUnit = 3.0, gramsText = "3")
        val h = harness(draft)

        h.controller.onComponentBasisChanged(1, true)
        assertEquals("20", h.meal.components.single().sugarsText)
        h.controller.onComponentBasisChanged(1, false)

        val back = h.meal.components.single()
        assertEquals("0.6", back.sugarsText)
        assertEquals(0.6, requireNotNull(back.sugarsValue()), 1e-12)
    }

    @Test
    fun aTypedPer100gValueSavesTheSameShare() = runMealFormTest {
        val draft = slice(carbs = "1").copy(proteinText = "0", fatText = "0", gramsPerUnit = 3.0, gramsText = "3")
        val h = harness(draft)
        h.controller.onComponentBasisChanged(1, true)

        h.controller.onComponentSugarsChanged(1, "10")

        assertEquals(0.3, requireNotNull(h.meal.components.single().toMealComponentOrNull()).sugarsShare ?: 0.0, 1e-9)
    }

    @Test
    fun aGramsChangeScalesTheSugarsWithTheOtherMacros() = runMealFormTest {
        val draft = slice(carbs = "10", sugars = "4").copy(gramsPerUnit = 20.0, gramsText = "20").anchoredNow()
        val h = harness(draft)

        h.controller.onComponentGramsChanged(1, "40")

        assertEquals("8", h.meal.components.single().sugarsText)
        assertEquals("20", h.meal.components.single().carbsText)
    }
}
