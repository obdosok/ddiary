package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormSearchTest {
    private fun TestScope.harness() = createMealHarness(this)
        .also { it.controller.onOpened(showFavourites = false) }

    private fun MealControllerHarness.seedOats() =
        mealRepository.seed(pastMeal().let { it.copy(meal = it.meal.copy(components = listOf(historyOats()))) })

    @Test
    fun focusingTheSearchShowsTheNewestMealsAndComponentsForAnEmptyQuery() = runMealFormTest {
        val h = harness()
        h.seedOats()

        h.controller.onSearchFocusChanged(true)
        advanceUntilIdle()

        assertTrue(h.meal.search.active)
        assertEquals(listOf(""), h.mealRepository.searchedComponents)
        assertEquals(listOf("Porridge with oats"), h.meal.search.meals.map { it.text })
        assertEquals(listOf("Oats"), h.meal.search.components.map { it.name })
    }

    @Test
    fun latinAndCyrillicQueriesFindPastMealsInAnyCase() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal())
        h.mealRepository.seed(pastMeal(id = "past-2", text = "Овсянка с мёдом", atMs = epochMs(2026, 12, 12, 8, 0)))
        h.controller.onSearchFocusChanged(true)

        h.controller.onSearchChanged("PORR")
        advanceUntilIdle()
        assertEquals(listOf("Porridge with oats"), h.meal.search.meals.map { it.text })
        assertEquals("PORR", h.meal.search.query)

        h.controller.onSearchChanged("ОВСЯН")
        advanceUntilIdle()
        assertEquals(listOf("Овсянка с мёдом"), h.meal.search.meals.map { it.text })
    }

    @Test
    fun foodsListHistoryFirstThenTheLibrary() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(
            pastMeal().let {
                it.copy(meal = it.meal.copy(components = listOf(historyOats().copy(name = "Oat bread"))))
            },
        )
        h.controller.onSearchFocusChanged(true)

        h.controller.onSearchChanged("bread")
        advanceUntilIdle()

        val foods = h.meal.search.components
        assertEquals(listOf("Oat bread", "Bread"), foods.map { it.name })
        assertEquals(listOf(MacroSource.HISTORY, MacroSource.LIBRARY), foods.map { it.macroSource })
    }

    @Test
    fun aMealPickOnAnEmptyFormFillsItAndTheSavedMealKeepsEverything() = runMealFormTest {
        val h = harness()
        val past = pastMeal()
        h.mealRepository.seed(past)
        h.controller.onSearchFocusChanged(true)
        h.controller.onSearchChanged("porr")
        advanceUntilIdle()

        h.controller.onSearchMealPicked(h.meal.search.meals.single())

        assertEquals("Porridge with oats", h.meal.description)
        assertEquals(1.5, h.meal.portionFactor)
        assertEquals(past.meal.duration, h.meal.duration)
        assertEquals(MealSearchState(), h.meal.search)
        assertEquals(past.meal.components.single(), h.meal.components.single().toMealComponentOrNull())
        h.controller.onSaveClicked()
        advanceUntilIdle()
        val saved = h.mealRepository.inserted.single().meal
        assertEquals(past.meal.components, saved.components)
        assertEquals(1.5, saved.portionFactor)
        assertEquals(past.meal.duration, saved.duration)
        assertEquals("Porridge with oats", saved.text)
    }

    @Test
    fun anImportedMealWithoutComponentsIsFoundAndPickedAsOnePortionNamedAfterIt() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(importedMeal(text = "Beet soup", carbs = 41.0, protein = 12.5, fat = 3.0))
        h.controller.onSearchFocusChanged(true)
        h.controller.onSearchChanged("beet")
        advanceUntilIdle()

        h.controller.onSearchMealPicked(h.meal.search.meals.single())

        assertEquals("Beet soup", h.meal.description)
        val portion = requireNotNull(h.meal.components.single().toMealComponentOrNull())
        assertEquals("Beet soup", portion.name)
        assertEquals(NaturalUnit.PORTION, portion.naturalUnit)
        assertEquals(41.0, portion.macrosPerUnit.carbsGrams)
    }

    @Test
    fun aMealPickOnAFormWithComponentsAppendsThemAndKeepsFactorDurationAndName() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal())
        h.controller.onComponentAdded("Old")
        val oldKey = requireNotNull(h.meal.expandedKey)
        h.controller.onDescriptionChanged("My lunch")
        h.controller.onSearchFocusChanged(true)
        advanceUntilIdle()

        h.controller.onSearchMealPicked(h.meal.search.meals.single())

        assertEquals("My lunch", h.meal.description)
        assertEquals(1.0, h.meal.portionFactor)
        assertNull(h.meal.duration)
        assertNull(h.meal.expandedKey)
        assertEquals(2, h.meal.components.size)
        assertEquals(oldKey, h.meal.components.first().key)
        assertNotEquals(oldKey, h.meal.components.last().key)
        assertEquals(pastMeal().meal.components.single(), h.meal.components.last().toMealComponentOrNull())
    }

    @Test
    fun aHistoryComponentPickKeepsItsSourceTextureUnitAndGramsAndOpensItsSheet() = runMealFormTest {
        val h = harness()
        h.seedOats()
        h.controller.onSearchFocusChanged(true)
        h.controller.onSearchChanged("oat")
        advanceUntilIdle()

        h.controller.onSearchComponentPicked(h.meal.search.components.single())

        val draft = h.meal.components.single()
        assertEquals(draft.key, h.meal.expandedKey)
        assertEquals(MacroSource.HISTORY, draft.macroSource)
        assertEquals(MealTexture.SOLID, draft.texture)
        assertEquals(NaturalUnit.SLICE, draft.unit)
        assertEquals(35.0, draft.gramsPerUnit)
        assertEquals(12.345, draft.carbsExact)
        assertEquals(MealSearchState(), h.meal.search)
        assertEquals("", h.meal.description)
    }

    @Test
    fun aLibraryComponentPickIsMarkedLibraryWithItsTexture() = runMealFormTest {
        val h = harness()
        h.controller.onSearchFocusChanged(true)
        h.controller.onSearchChanged("bre")
        advanceUntilIdle()
        assertEquals(MacroSource.LIBRARY, h.meal.search.components.single().macroSource)

        h.controller.onSearchComponentPicked(h.meal.search.components.single())

        val draft = h.meal.components.single()
        assertEquals(MacroSource.LIBRARY, draft.macroSource)
        assertEquals(MealTexture.SOFT, draft.texture)
        assertEquals(16.0, draft.carbsExact)
        assertNull(draft.smallGrams)
        assertNull(draft.largeGrams)
    }

    @Test
    fun theNewFoodRowAddsAnEmptyComponentWithTheTypedNameAndOpensItsSheet() = runMealFormTest {
        val h = harness()
        h.controller.onSearchFocusChanged(true)
        h.controller.onSearchChanged("  Kefir ")
        advanceUntilIdle()

        h.controller.onSearchNewPicked()

        val draft = h.meal.components.single()
        assertEquals("Kefir", draft.nameText)
        assertEquals(MacroSource.MANUAL, draft.macroSource)
        assertEquals(draft.key, h.meal.expandedKey)
        assertEquals(MealSearchState(), h.meal.search)
    }

    @Test
    fun aBlankNewFoodTextAddsNothing() = runMealFormTest {
        val h = harness()
        h.controller.onSearchFocusChanged(true)
        h.controller.onSearchChanged("   ")

        h.controller.onSearchNewPicked()

        assertTrue(h.meal.components.isEmpty())
    }

    @Test
    fun closingTheSearchKeepsTheFormAsItWas() = runMealFormTest {
        val h = harness()
        h.controller.onComponentAdded("Old")
        h.controller.onComponentCollapsed()
        val before = h.meal.copy(search = MealSearchState())
        h.controller.onSearchFocusChanged(true)
        h.controller.onSearchChanged("por")

        h.controller.onSearchClosed()

        assertEquals(before, h.meal)
    }

    @Test
    fun aNewerQueryCancelsTheOlderAndALateOldResultIsDropped() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal())
        val gate = CompletableDeferred<Unit>()
        h.mealRepository.searchGates["por"] = gate
        h.controller.onSearchFocusChanged(true)
        h.controller.onSearchChanged("por")
        advanceTimeBy(1_000)

        h.controller.onSearchChanged("porr")
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals("porr", h.meal.search.resultsQuery)
        assertEquals(listOf("por", "porr"), h.mealRepository.searchedMeals)
    }

    @Test
    fun aResultArrivingAfterTheSearchClosedIsDropped() = runMealFormTest {
        val h = harness()
        h.seedOats()
        val gate = CompletableDeferred<Unit>()
        h.mealRepository.searchGates[""] = gate
        h.controller.onSearchFocusChanged(true)
        advanceTimeBy(1_000)

        h.store.updateMeal { it.copy(search = MealSearchState()) }
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(MealSearchState(), h.meal.search)
    }

    @Test
    fun aFailedLookupIsLoggedOnceWithoutTheQueryAndLeavesNoResults() = runMealFormTest {
        val h = harness()
        h.controller.onSearchFocusChanged(true)
        advanceUntilIdle()
        h.mealRepository.searchFailure = IOException("disk failure")

        h.controller.onSearchChanged("secret-food")
        advanceUntilIdle()

        val record = h.logger.records.single()
        assertEquals(LogEventCode("ui.meal_suggest_failed"), record.eventCode)
        assertTrue(!record.error.toString().contains("secret-food"))
        assertTrue(h.meal.search.components.isEmpty() && h.meal.search.meals.isEmpty())
        h.controller.onSearchNewPicked()
        assertEquals(listOf("secret-food"), h.meal.components.map { it.nameText })
    }

    @Test
    fun aCancelledLookupIsRethrownNotLogged() = runMealFormTest {
        val h = harness()
        h.mealRepository.searchFailure = CancellationException("cancelled")

        h.controller.onSearchFocusChanged(true)
        advanceUntilIdle()

        assertTrue(h.logger.records.isEmpty())
        assertTrue(h.meal.search.meals.isEmpty())
    }

    @Test
    fun closingTheSheetCancelsTheLookupAndOpeningAgainDropsTheSearch() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal())
        val gate = CompletableDeferred<Unit>()
        h.mealRepository.searchGates["porr"] = gate
        h.controller.onSearchFocusChanged(true)
        h.controller.onSearchChanged("porr")
        advanceTimeBy(1_000)
        val lookup = requireNotNull(h.controller.searchJob)

        h.controller.onClosed()
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(lookup.isCancelled)
        assertTrue(h.meal.search.meals.isEmpty())
        h.controller.onOpened(showFavourites = false)
        assertEquals(MealSearchState(), h.meal.search)
    }

    @Test
    fun theSavedTextIsBuiltFromComponentNamesUnlessANameIsTyped() = runMealFormTest {
        val h = harness()
        h.store.updateMeal {
            it.copy(
                components = listOf(
                    mealDraft().copy(nameText = " Rice "),
                    mealDraft().copy(key = 2, nameText = "Egg"),
                ),
            )
        }

        h.controller.onSaveClicked()
        advanceUntilIdle()

        assertEquals("Rice, Egg", h.mealRepository.inserted.single().meal.text)
    }

    @Test
    fun aTypedNameIsSavedInsteadOfTheComponentNames() = runMealFormTest {
        val h = harness()
        h.store.updateMeal { it.copy(components = listOf(mealDraft())) }
        h.controller.onDescriptionChanged("Lunch")

        h.controller.onSaveClicked()
        advanceUntilIdle()

        assertEquals("Lunch", h.mealRepository.inserted.single().meal.text)
    }

    @Test
    fun losingFocusWithAnEmptyFieldReturnsToTheIdleForm() = runMealFormTest {
        val h = harness()
        h.controller.onSearchFocusChanged(true)
        advanceUntilIdle()

        h.controller.onSearchFocusChanged(false)

        assertEquals(MealSearchState(), h.meal.search)
    }

    @Test
    fun losingFocusWithTextKeepsTheResultsShown() = runMealFormTest {
        val h = harness()
        h.controller.onSearchFocusChanged(true)
        h.controller.onSearchChanged("por")
        advanceUntilIdle()

        h.controller.onSearchFocusChanged(false)

        assertTrue(h.meal.search.active)
        assertEquals("por", h.meal.search.query)
    }
}
