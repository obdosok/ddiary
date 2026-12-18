package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormBasisAndSizeTest {
    private fun TestScope.harness(draft: MealComponentDraft) =
        createMealHarness(scope = this, meal = MealFormUiState(components = listOf(draft)))

    private fun sliceOf3g() = mealDraft().copy(
        carbsText = "1",
        carbsExact = 1.0,
        proteinText = "0.5",
        proteinExact = 0.5,
        fatText = "0",
        fatExact = 0.0,
        gramsPerUnit = 3.0,
        gramsText = "3",
    )

    @Test
    fun switchingToPer100gShowsTheConvertedValueAndKeepsTheExactPerUnitValue() = runMealFormTest {
        val h = harness(sliceOf3g())

        h.controller.onComponentBasisChanged(1, true)

        val draft = h.meal.components.single()
        assertTrue(draft.per100g)
        assertEquals("33.3", draft.carbsText)
        assertEquals("16.7", draft.proteinText)
        assertEquals(1.0, draft.carbsExact)
        assertEquals(1.0, requireNotNull(draft.carbsValue()), 0.0)
    }

    @Test
    fun aPer100gRoundTripReturnsTheOriginalValuesExactly() = runMealFormTest {
        val original = sliceOf3g().copy(carbsText = "0.3333", carbsExact = 1.0 / 3.0)
        val h = harness(original)

        h.controller.onComponentBasisChanged(1, true)
        h.controller.onComponentBasisChanged(1, false)

        val draft = h.meal.components.single()
        assertFalse(draft.per100g)
        assertEquals(1.0 / 3.0, draft.carbsValue())
        assertEquals(0.5, draft.proteinValue())
        assertEquals(1.0 / 3.0, requireNotNull(draft.toMealComponentOrNull()).macrosPerUnit.carbsGrams)
    }

    @Test
    fun aTypedPer100gValueIsStoredPerUnitThroughTheExactGrams() = runMealFormTest {
        val h = harness(sliceOf3g())
        h.controller.onComponentBasisChanged(1, true)

        h.controller.onComponentCarbsChanged(1, "33.4")

        val component = requireNotNull(h.meal.components.single().toMealComponentOrNull())
        assertEquals(33.4 * 3.0 / 100.0, component.macrosPerUnit.carbsGrams, 1e-12)
        assertEquals(3.0, component.gramsPerUnit)
        h.controller.onComponentBasisChanged(1, false)
        assertEquals(33.4 * 3.0 / 100.0, requireNotNull(h.meal.components.single().carbsExact), 1e-12)
    }

    @Test
    fun theGramUnitAlwaysHasThePer100gBasisAndChecksTheWeightPerUnit() = runMealFormTest {
        val grams = mealDraft().copy(unit = NaturalUnit.G, carbsText = "0.5", proteinText = "0", fatText = "0")
        val h = harness(grams)

        h.controller.onComponentBasisChanged(1, true)
        assertEquals("50", h.meal.components.single().carbsText)

        h.controller.onComponentCarbsChanged(1, "120")
        h.controller.onSaveClicked()
        assertEquals(MealValidationError.OverWeight(1.0), h.meal.errors.getValue(1).overWeight)
        h.controller.onComponentCarbsChanged(1, "60")
        val saved = requireNotNull(h.meal.components.single().toMealComponentOrNull())
        assertEquals(0.6, saved.macrosPerUnit.carbsGrams, 1e-12)
    }

    @Test
    fun aUserUnitWithoutGramsCannotUsePer100g() = runMealFormTest {
        val h = harness(mealDraft().copy(unit = NaturalUnit("handful")))

        h.controller.onComponentBasisChanged(1, true)

        assertFalse(h.meal.components.single().per100g)
        assertNull(h.meal.components.single().gramsLimit())
    }

    @Test
    fun changingTheUnitLeavesPer100gFirst() = runMealFormTest {
        val h = harness(sliceOf3g())
        h.controller.onComponentBasisChanged(1, true)

        h.controller.onUnitSelected(1, "g")

        val draft = h.meal.components.single()
        assertFalse(draft.per100g)
        assertEquals(1.0 / 3.0, requireNotNull(draft.carbsExact), 1e-12)
    }

    @Test
    fun aSizeChipRescalesThePerUnitMacrosByTheGramsRatio() = runMealFormTest {
        val bread = mealDraft().copy(
            carbsText = "20",
            proteinText = "4",
            fatText = "2",
            gramsPerUnit = 40.0,
            gramsText = "40",
            smallGrams = 30.0,
            largeGrams = 60.0,
        ).anchoredNow()
        val h = harness(bread)

        h.controller.onComponentSizeSelected(1, MealSize.LARGE)

        var draft = h.meal.components.single()
        assertEquals(60.0, draft.gramsPerUnit)
        assertEquals("60", draft.gramsText)
        assertEquals(30.0, draft.carbsValue())
        assertEquals(6.0, draft.proteinValue())
        assertEquals(3.0, draft.fatValue())

        h.controller.onComponentSizeSelected(1, MealSize.SMALL)
        draft = h.meal.components.single()
        assertEquals(15.0, draft.carbsValue())
        h.controller.onComponentSizeSelected(1, MealSize.MEDIUM)
        assertEquals(30.0, h.meal.components.single().gramsPerUnit)
        assertEquals(15.0, h.meal.components.single().carbsValue())
    }

    @Test
    fun aSizeChipWithUnknownOldGramsKeepsTheMacros() = runMealFormTest {
        val h = harness(mealDraft().copy(smallGrams = 30.0, carbsText = "20"))

        h.controller.onComponentSizeSelected(1, MealSize.SMALL)

        val draft = h.meal.components.single()
        assertEquals(30.0, draft.gramsPerUnit)
        assertEquals("20", draft.carbsText)
        assertEquals(20.0, draft.carbsValue())
    }

    @Test
    fun typedGramsRescaleMacrosAndKeepPer100gValuesFixed() = runMealFormTest {
        val h = harness(sliceOf3g().copy(gramsPerUnit = 40.0, gramsText = "40", carbsText = "20", carbsExact = 20.0))
        h.controller.onComponentBasisChanged(1, true)
        assertEquals("50", h.meal.components.single().carbsText)

        h.controller.onComponentGramsChanged(1, "80")

        val draft = h.meal.components.single()
        assertEquals(80.0, draft.gramsPerUnit)
        assertEquals("50", draft.carbsText)
        assertEquals(40.0, draft.carbsValue())
    }

    @Test
    fun aRescaleThatIsNotFiniteIsSkippedAndTheValuesAreKept() = runMealFormTest {
        val huge = mealDraft().copy(carbsText = "1e0", carbsExact = 1.0e308, gramsPerUnit = 1.0, gramsText = "1")
        val h = harness(huge)

        h.controller.onComponentGramsChanged(1, "1000")

        val draft = h.meal.components.single()
        assertEquals(1000.0, draft.gramsPerUnit)
        assertEquals(1.0e308, draft.carbsExact)
    }

    @Test
    fun invalidGramsShowInlineErrorsAndBlankClearsTheGramsAndPer100g() = runMealFormTest {
        val h = harness(sliceOf3g())

        h.controller.onComponentGramsChanged(1, "abc")
        h.controller.onSaveClicked()
        assertEquals(MealValidationError.NotANumber, h.meal.errors.getValue(1).grams)
        val afterText = h.meal.components.single()
        assertNull(afterText.gramsPerUnit)
        assertFalse(afterText.per100g)
        assertEquals(1.0, afterText.carbsValue())

        h.controller.onComponentGramsChanged(1, "3")
        h.controller.onComponentBasisChanged(1, true)
        h.controller.onComponentGramsChanged(1, "0")
        h.controller.onSaveClicked()
        assertEquals(MealValidationError.NotPositive, h.meal.errors.getValue(1).grams)
        assertNull(h.meal.components.single().toMealComponentOrNull())
        val afterZero = h.meal.components.single()
        assertNull(afterZero.gramsPerUnit)
        assertFalse(afterZero.per100g)
        assertEquals(1.0, afterZero.carbsValue())

        h.controller.onComponentGramsChanged(1, "3")
        h.controller.onComponentBasisChanged(1, true)
        h.controller.onComponentGramsChanged(1, "")
        val cleared = h.meal.components.single()
        assertNull(cleared.gramsPerUnit)
        assertFalse(cleared.per100g)
        assertNull(cleared.gramsError())
        assertEquals(1.0, cleared.carbsValue())
    }

    @Test
    fun textureTapSelectsAndASecondTapClears() = runMealFormTest {
        val h = harness(mealDraft())

        h.controller.onComponentTextureSelected(1, MealTexture.SOFT)
        assertEquals(MealTexture.SOFT, h.meal.components.single().texture)
        h.controller.onComponentTextureSelected(1, MealTexture.SOLID)
        assertEquals(MealTexture.SOLID, h.meal.components.single().texture)
        h.controller.onComponentTextureSelected(1, MealTexture.SOLID)
        assertNull(h.meal.components.single().texture)
    }

    @Test
    fun textureAndGramsReachTheSavedComponent() = runMealFormTest {
        val h = harness(sliceOf3g())
        h.controller.onComponentTextureSelected(1, MealTexture.LIQUID)

        h.controller.onSaveClicked()
        advanceUntilIdle()

        val saved = h.mealRepository.inserted.single().meal.components.single()
        assertEquals(MealTexture.LIQUID, saved.texture)
        assertEquals(3.0, saved.gramsPerUnit)
    }
}
