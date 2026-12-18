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

class MealFormSuggestTest {
    private fun TestScope.harness() =
        createMealHarness(this).also { it.controller.onOpened(showFavourites = false) }

    @Test
    fun aQueryUnderTwoCharactersShowsNothingAndReadsNothing() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal())

        h.controller.onDescriptionChanged("P")
        advanceUntilIdle()
        h.controller.onDescriptionChanged(" p ")
        advanceUntilIdle()

        assertEquals(MealSuggestionsState(), h.meal.suggestions)
        assertTrue(h.mealRepository.searchedMeals.isEmpty())
    }

    @Test
    fun latinAndCyrillicQueriesFindPastMealsAndComponentsInAnyCase() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal())
        h.mealRepository.seed(pastMeal(id = "past-2", text = "Овсянка с мёдом", atMs = epochMs(2026, 12, 12, 8, 0)))

        h.controller.onDescriptionChanged("PORR")
        advanceUntilIdle()
        assertEquals(listOf("Porridge with oats"), h.meal.suggestions.meals.map { it.text })
        assertEquals("PORR", h.meal.suggestions.query)

        h.controller.onDescriptionChanged("ОВСЯН")
        advanceUntilIdle()
        assertEquals(listOf("Овсянка с мёдом"), h.meal.suggestions.meals.map { it.text })
    }

    @Test
    fun aMealPickCopiesComponentsUnscaledWithFactorAndDurationAndTheSavedMealKeepsThem() = runMealFormTest {
        val h = harness()
        val past = pastMeal()
        h.mealRepository.seed(past)
        h.controller.onDescriptionChanged("porr")
        advanceUntilIdle()
        h.controller.onComponentAdded("Old")
        val oldKey = requireNotNull(h.meal.expandedKey)

        h.controller.onMealSuggestionPicked(h.meal.suggestions.meals.single())

        assertEquals("Porridge with oats", h.meal.description)
        assertEquals(1.5, h.meal.portionFactor)
        assertEquals(past.meal.duration, h.meal.duration)
        assertEquals(MealSuggestionsState(), h.meal.suggestions)
        val draft = h.meal.components.single()
        assertNotEquals(oldKey, draft.key)
        assertEquals(past.meal.components.single(), draft.toMealComponentOrNull())
        h.controller.onSaveClicked()
        advanceUntilIdle()
        val saved = h.mealRepository.inserted.single().meal
        assertEquals(past.meal.components, saved.components)
        assertEquals(1.5, saved.portionFactor)
        assertEquals(past.meal.duration, saved.duration)
        assertEquals("Porridge with oats", saved.text)
    }

    @Test
    fun aHistoryComponentPickKeepsItsSourceTextureUnitAndGramsAndExpands() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal().let { it.copy(meal = it.meal.copy(components = listOf(historyOats()))) })
        h.controller.onDescriptionChanged("oat")
        advanceUntilIdle()

        h.controller.onComponentSuggestionPicked(h.meal.suggestions.components.single())

        val draft = h.meal.components.single()
        assertEquals(draft.key, h.meal.expandedKey)
        assertEquals(MacroSource.HISTORY, draft.macroSource)
        assertEquals(MealTexture.SOLID, draft.texture)
        assertEquals(NaturalUnit.SLICE, draft.unit)
        assertEquals(35.0, draft.gramsPerUnit)
        assertEquals(12.345, draft.carbsExact)
        assertEquals(MealSuggestionsState(), h.meal.suggestions)
        assertEquals("oat", h.meal.description)
    }

    @Test
    fun aLibraryComponentPickIsMarkedLibraryWithItsTexture() = runMealFormTest {
        val h = harness()
        h.controller.onDescriptionChanged("bre")
        advanceUntilIdle()
        assertEquals(MacroSource.LIBRARY, h.meal.suggestions.components.single().macroSource)

        h.controller.onComponentSuggestionPicked(h.meal.suggestions.components.single())

        val draft = h.meal.components.single()
        assertEquals(MacroSource.LIBRARY, draft.macroSource)
        assertEquals(MealTexture.SOFT, draft.texture)
        assertEquals(16.0, draft.carbsExact)
        assertNull(draft.smallGrams)
        assertNull(draft.largeGrams)
    }

    @Test
    fun aNewerQueryCancelsTheOlderAndALateOldResultIsDropped() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal())
        val gate = CompletableDeferred<Unit>()
        h.mealRepository.searchGates["por"] = gate
        h.controller.onDescriptionChanged("por")
        advanceTimeBy(1_000)

        h.controller.onDescriptionChanged("porr")
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals("porr", h.meal.suggestions.query)
        assertEquals(listOf("por", "porr"), h.mealRepository.searchedMeals)
    }

    @Test
    fun aResultForAFieldThatNoLongerHoldsItsQueryIsDropped() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal())
        val gate = CompletableDeferred<Unit>()
        h.mealRepository.searchGates["por"] = gate
        h.controller.onDescriptionChanged("por")
        advanceTimeBy(1_000)

        h.store.updateMeal { it.copy(description = "something else") }
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(MealSuggestionsState(), h.meal.suggestions)
    }

    @Test
    fun aFailedLookupIsLoggedOnceWithoutTheQueryAndTheFormStaysUsable() = runMealFormTest {
        val h = harness()
        h.mealRepository.searchFailure = IOException("disk failure")

        h.controller.onDescriptionChanged("secret-meal")
        advanceUntilIdle()

        val record = h.logger.records.single()
        assertEquals(LogEventCode("ui.meal_suggest_failed"), record.eventCode)
        assertTrue(!record.error.toString().contains("secret-meal"))
        assertEquals(MealSuggestionsState(), h.meal.suggestions)
        h.controller.onComponentAdded("Oats")
        assertEquals(listOf("Oats"), h.meal.components.map { it.nameText })
    }

    @Test
    fun aCancelledLookupIsRethrownNotLogged() = runMealFormTest {
        val h = harness()
        h.mealRepository.searchFailure = CancellationException("cancelled")

        h.controller.onDescriptionChanged("porr")
        advanceUntilIdle()

        assertTrue(h.logger.records.isEmpty())
        assertEquals(MealSuggestionsState(), h.meal.suggestions)
    }

    @Test
    fun suggestionsClearWhenTheFieldIsEmptiedAndWhenTheSheetCloses() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal())
        h.controller.onDescriptionChanged("porr")
        advanceUntilIdle()
        assertTrue(h.meal.suggestions.meals.isNotEmpty())

        h.controller.onDescriptionChanged("p")
        advanceUntilIdle()
        assertEquals(MealSuggestionsState(), h.meal.suggestions)

        val gate = CompletableDeferred<Unit>()
        h.mealRepository.searchGates["porr"] = gate
        h.controller.onDescriptionChanged("porr")
        advanceTimeBy(1_000)
        val lookup = requireNotNull(h.controller.suggestJob)

        h.controller.onClosed()
        gate.complete(Unit)
        advanceUntilIdle()

        // The description still holds "porr", so only the cancellation keeps the late result out.
        assertTrue(lookup.isCancelled)
        assertEquals(MealSuggestionsState(), h.meal.suggestions)
    }

    @Test
    fun openingTheFormAgainDropsOldSuggestionsAndSearch() = runMealFormTest {
        val h = harness()
        h.mealRepository.seed(pastMeal())
        h.controller.onDescriptionChanged("porr")
        h.controller.onComponentSearchOpened()
        advanceUntilIdle()

        h.controller.onOpened(showFavourites = false)

        assertEquals(MealSuggestionsState(), h.meal.suggestions)
        assertEquals(ComponentSearchState(), h.meal.componentSearch)
    }
}
