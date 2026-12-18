package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.domain.meal.MacroSource
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormComponentSearchTest {
    private fun TestScope.harness() = createMealHarness(this)
        .also { it.controller.onOpened(showFavourites = false) }

    private fun MealControllerHarness.seedOats() =
        mealRepository.seed(pastMeal().let { it.copy(meal = it.meal.copy(components = listOf(historyOats()))) })

    @Test
    fun openingTheSearchShowsTheLatestComponentsForAnEmptyQuery() = runMealFormTest {
        val h = harness()
        h.seedOats()

        h.controller.onComponentSearchOpened()
        advanceUntilIdle()

        assertTrue(h.meal.componentSearch.open)
        assertEquals(listOf(""), h.mealRepository.searchedComponents)
        assertEquals(listOf("Oats"), h.meal.componentSearch.results.map { it.name })
    }

    @Test
    fun typingSearchesHistoryFirstThenTheLibrary() = runMealFormTest {
        val h = harness()
        h.seedOats()
        h.mealRepository.seed(
            pastMeal(id = "past-2").let {
                it.copy(meal = it.meal.copy(components = listOf(historyOats().copy(name = "Oat bread"))))
            },
        )
        h.controller.onComponentSearchOpened()

        h.controller.onComponentSearchChanged("oat")
        advanceUntilIdle()
        h.controller.onComponentSearchChanged("bread")
        advanceUntilIdle()

        val results = h.meal.componentSearch.results
        assertEquals(listOf("Oat bread", "Bread"), results.map { it.name })
        assertEquals(listOf(MacroSource.HISTORY, MacroSource.LIBRARY), results.map { it.macroSource })
    }

    @Test
    fun aPickAddsTheComponentWithItsSourceAndExpandsItAndClosesTheSearch() = runMealFormTest {
        val h = harness()
        h.seedOats()
        h.controller.onComponentSearchOpened()
        advanceUntilIdle()

        h.controller.onComponentSearchPicked(h.meal.componentSearch.results.single())

        val draft = h.meal.components.single()
        assertEquals(draft.key, h.meal.expandedKey)
        assertEquals(MacroSource.HISTORY, draft.macroSource)
        assertEquals(12.345, draft.carbsExact)
        assertEquals(ComponentSearchState(), h.meal.componentSearch)
    }

    @Test
    fun theNewComponentRowAddsAnEmptyComponentWithTheTypedName() = runMealFormTest {
        val h = harness()
        h.controller.onComponentSearchOpened()
        h.controller.onComponentSearchChanged("  Kefir ")
        advanceUntilIdle()

        h.controller.onComponentSearchNewPicked()

        val draft = h.meal.components.single()
        assertEquals("Kefir", draft.nameText)
        assertEquals(MacroSource.MANUAL, draft.macroSource)
        assertEquals(draft.key, h.meal.expandedKey)
        assertEquals(ComponentSearchState(), h.meal.componentSearch)
    }

    @Test
    fun aBlankNewComponentTextAddsNothing() = runMealFormTest {
        val h = harness()
        h.controller.onComponentSearchOpened()
        h.controller.onComponentSearchChanged("   ")

        h.controller.onComponentSearchNewPicked()

        assertTrue(h.meal.components.isEmpty())
    }

    @Test
    fun aNewerSearchCancelsTheOlderAndALateOldResultIsDropped() = runMealFormTest {
        val h = harness()
        h.seedOats()
        val gate = CompletableDeferred<Unit>()
        h.mealRepository.searchGates["oa"] = gate
        h.controller.onComponentSearchOpened()
        h.controller.onComponentSearchChanged("oa")
        advanceTimeBy(1_000)

        h.controller.onComponentSearchChanged("oats")
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals("oats", h.meal.componentSearch.resultsQuery)
    }

    @Test
    fun aResultArrivingAfterTheSearchClosedIsDropped() = runMealFormTest {
        val h = harness()
        h.seedOats()
        val gate = CompletableDeferred<Unit>()
        h.mealRepository.searchGates[""] = gate
        h.controller.onComponentSearchOpened()
        advanceTimeBy(1_000)

        h.store.updateMeal { it.copy(componentSearch = ComponentSearchState()) }
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(ComponentSearchState(), h.meal.componentSearch)
    }

    @Test
    fun aFailedSearchIsLoggedOnceWithoutTheQueryAndLeavesNoResults() = runMealFormTest {
        val h = harness()
        h.controller.onComponentSearchOpened()
        advanceUntilIdle()
        h.mealRepository.searchFailure = IOException("disk failure")

        h.controller.onComponentSearchChanged("secret-food")
        advanceUntilIdle()

        val record = h.logger.records.single()
        assertEquals(LogEventCode("ui.meal_suggest_failed"), record.eventCode)
        assertTrue(!record.error.toString().contains("secret-food"))
        assertTrue(h.meal.componentSearch.results.isEmpty())
        h.controller.onComponentSearchNewPicked()
        assertEquals(listOf("secret-food"), h.meal.components.map { it.nameText })
    }
}
