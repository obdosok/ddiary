package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.Macronutrients
import kotlin.test.assertEquals
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Test

/** A pick carries the saved factor in the amounts and leaves the form at ×1 (D454). */
class MealFormFactorIntoCountsTest {
    private enum class Pick { PAST_ROW, FAVOURITE_ROW, SEARCH }

    @Test
    fun everyPickOfADoubledOrPartMealMultipliesTheAmountsAndKeepsTheTotals() = runMealFormTest {
        for (pick in Pick.entries) {
            for (factor in listOf(2.0, 0.75)) {
                for (onComponents in listOf(false, true)) {
                    checkPick(pick, factor, onComponents)
                }
            }
        }
    }

    private fun TestScope.checkPick(pick: Pick, factor: Double, onComponents: Boolean) {
        val case = "$pick ×$factor, form with components: $onComponents"
        val h = createMealHarness(this)
        val source = pastMeal(portionFactor = factor)
        if (pick == Pick.FAVOURITE_ROW) {
            h.favouriteRepository.seed(
                mealFavourite(portionFactor = factor).copy(components = source.meal.components),
            )
        } else {
            h.mealRepository.seed(source)
        }
        h.controller.onOpened()
        advanceUntilIdle()
        if (onComponents) addSliceOats(h.controller)
        val before = h.meal.totalMacros

        when (pick) {
            Pick.SEARCH -> {
                h.controller.onSearchFocusChanged(true)
                advanceUntilIdle()
                h.controller.onSearchMealPicked(h.meal.search.meals.single())
            }
            else -> h.controller.onQuickMealPicked(h.meal.quick.single())
        }

        assertEquals(1.0, h.meal.portionFactor, case)
        assertEquals(1.0 / 3.0 * factor, h.meal.components.last().countExact, case)
        assertTotals(before, source.meal.components.single().totalMacros, factor, h.meal.totalMacros, case)

        // Food added after the pick counts once.
        val picked = h.meal.totalMacros
        addSliceOats(h.controller)
        assertTotals(picked, Macronutrients(30.0, 5.0, 3.0), 1.0, h.meal.totalMacros, case)
    }

    private fun assertTotals(
        base: Macronutrients,
        added: Macronutrients,
        factor: Double,
        actual: Macronutrients,
        case: String,
    ) {
        assertEquals(base.carbsGrams + added.carbsGrams * factor, actual.carbsGrams, TOLERANCE, case)
        assertEquals(base.proteinGrams + added.proteinGrams * factor, actual.proteinGrams, TOLERANCE, case)
        assertEquals(base.fatGrams + added.fatGrams * factor, actual.fatGrams, TOLERANCE, case)
    }

    @Test
    fun anImportedMealIsStillOnePortion() = runMealFormTest {
        val h = createMealHarness(this)
        h.mealRepository.seed(importedMeal(text = "Beet soup", carbs = 41.0, protein = 12.5, fat = 3.0))
        h.controller.onOpened()
        advanceUntilIdle()

        h.controller.onQuickMealPicked(h.meal.quick.single())

        assertEquals(1.0, h.meal.portionFactor)
        assertEquals(1.0, h.meal.components.single().countExact)
        assertTotals(Macronutrients(0.0, 0.0, 0.0), Macronutrients(41.0, 12.5, 3.0), 1.0, h.meal.totalMacros, "import")
    }

    @Test
    fun theEditorOfADoubledMealKeepsItsFactorAndAnUnchangedSaveWritesNothing() = runMealFormTest {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        val stored = storedMeal(portionFactor = 2.0)
        viewModel.openMeal(stored, repository)
        advanceUntilIdle()

        assertEquals(2.0, viewModel.state.value.meal.portionFactor)
        assertEquals(1.0 / 3.0, viewModel.state.value.meal.components.single().countExact)
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertEquals(emptyList(), repository.inserted.filter { it.id != stored.id })
        assertEquals(emptyList(), repository.updated)
        assertEquals(stored.meal, repository.findActiveById(stored.id)?.meal)
    }

    private companion object {
        const val TOLERANCE = 1e-9
    }
}
