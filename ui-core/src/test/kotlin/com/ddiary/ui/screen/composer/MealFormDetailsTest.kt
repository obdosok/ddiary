package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealTexture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormDetailsTest {
    @Test
    fun theDetailsToggleOpensAndClosesAndIsNotAChange() = runMealFormTest {
        val h = createMealHarness(scope = this)

        h.controller.onDetailsToggled()
        assertTrue(h.meal.detailsExpanded)
        assertFalse(h.meal.differsFromOpening())
        h.controller.onDetailsToggled()
        assertFalse(h.meal.detailsExpanded)
    }

    @Test
    fun portionFactorIgnoresValuesThatAreNotFiniteAndPositive() = runMealFormTest {
        val h = createMealHarness(scope = this)

        h.controller.onPortionFactorChanged(1.5)
        listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY).forEach { h.controller.onPortionFactorChanged(it) }

        assertEquals(1.5, h.meal.portionFactor)
    }

    @Test
    fun theStepperMovesByHalfAndStopsBeforeZero() = runMealFormTest {
        val h = createMealHarness(scope = this)

        h.controller.onPortionFactorIncremented()
        assertEquals(1.5, h.meal.portionFactor)
        h.controller.onPortionFactorDecremented()
        h.controller.onPortionFactorDecremented()
        assertEquals(0.5, h.meal.portionFactor)
        h.controller.onPortionFactorDecremented()
        assertEquals(0.5, h.meal.portionFactor)
    }

    @Test
    fun aSecondTapOnTheSameDurationClearsIt() = runMealFormTest {
        val h = createMealHarness(scope = this)

        h.controller.onDurationSelected(MealDuration.ABOUT_30)
        assertEquals(MealDuration.ABOUT_30, h.meal.duration)
        h.controller.onDurationSelected(MealDuration.OVER_45)
        assertEquals(MealDuration.OVER_45, h.meal.duration)
        h.controller.onDurationSelected(MealDuration.OVER_45)
        assertNull(h.meal.duration)
    }

    @Test
    fun aFactorFromTheStepperReachesTheSavedMealAndTheTotals() = runMealFormTest {
        val draft = mealDraft().copy(countText = "2", carbsText = "10", proteinText = "4", fatText = "2")
        val h = createMealHarness(scope = this, meal = MealFormUiState(components = listOf(draft)))

        h.controller.onPortionFactorIncremented()
        h.controller.onDurationSelected(MealDuration.ABOUT_15)
        assertEquals(30.0, h.meal.totalMacros.carbsGrams, 1e-9)
        h.controller.onSaveClicked()
        advanceUntilIdle()

        val saved = h.mealRepository.inserted.single().meal
        assertEquals(1.5, saved.portionFactor)
        assertEquals(MealDuration.ABOUT_15, saved.duration)
        assertEquals(30.0, saved.totalMacros.carbsGrams, 1e-9)
    }

    @Test
    fun dirtyDetectionCoversTextureBasisGramsFactorAndDuration() = runMealFormTest {
        val draft = mealDraft().copy(gramsPerUnit = 30.0, gramsText = "30")
        val opened = MealFormUiState(components = listOf(draft), openingComponents = listOf(draft))
        val h = createMealHarness(scope = this, meal = opened)
        assertFalse(h.meal.differsFromOpening())

        h.controller.onComponentTextureSelected(1, MealTexture.SOFT)
        assertTrue(h.meal.differsFromOpening())
        h.controller.onComponentTextureSelected(1, MealTexture.SOFT)
        assertFalse(h.meal.differsFromOpening())

        h.controller.onComponentBasisChanged(1, true)
        assertTrue(h.meal.differsFromOpening())
        h.controller.onComponentBasisChanged(1, false)
        assertEquals(10.0, h.meal.components.single().carbsValue())
        assertTrue(h.meal.differsFromOpening())

        h.controller.onComponentGramsChanged(1, "40")
        assertTrue(h.meal.differsFromOpening())
        h.controller.onComponentGramsChanged(1, "30")
        h.controller.onPortionFactorIncremented()
        assertTrue(h.meal.differsFromOpening())
        h.controller.onPortionFactorDecremented()
        h.controller.onDurationSelected(MealDuration.AT_ONCE)
        assertTrue(h.meal.differsFromOpening())
    }
}
