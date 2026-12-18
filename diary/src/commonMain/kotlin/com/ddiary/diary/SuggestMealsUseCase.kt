package com.ddiary.diary

import com.ddiary.domain.meal.FoodDefaultItem
import com.ddiary.domain.meal.FoodDefaultsSource
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Meal description and component suggestions from past meals, past components, and the food
 * library (docs/specs/0004-diary.md; D157). Queries are trimmed and lower-cased in Kotlin before
 * the bounded SQL-side reads; imported meals without components are never suggested.
 */
class SuggestMealsUseCase(
    private val meals: MealRepository,
    private val foodDefaults: FoodDefaultsSource,
    private val ioDispatcher: CoroutineDispatcher,
    private val appLanguage: () -> String,
) {
    suspend fun suggest(query: String): MealSuggestions {
        val normalized = query.trim().lowercase()
        if (normalized.length < MIN_QUERY_LENGTH) {
            return MealSuggestions(meals = emptyList(), components = emptyList())
        }
        // A wider SQL window keeps duplicate texts from starving older distinct meal suggestions.
        val mealSuggestions = meals.searchMeals(normalized, SUGGESTION_LIMIT * MEAL_DEDUP_FACTOR)
            .distinctBy { it.meal.text.trim().lowercase() }
            .map { it.meal }
            .take(SUGGESTION_LIMIT)
        val historyComponents = historyComponents(normalized, SUGGESTION_LIMIT)
        val components = if (historyComponents.size >= SUGGESTION_LIMIT) {
            historyComponents.take(SUGGESTION_LIMIT)
        } else {
            val libraryItems = withContext(ioDispatcher) { foodDefaults.lookup(normalized) }
            mergeWithLibrary(historyComponents, libraryItems, SUGGESTION_LIMIT)
        }
        return MealSuggestions(meals = mealSuggestions, components = components)
    }

    suspend fun searchComponents(query: String): List<MealComponent> {
        val normalized = query.trim().lowercase()
        val historyComponents = historyComponents(normalized, COMPONENT_SEARCH_LIMIT)
        if (historyComponents.size >= COMPONENT_SEARCH_LIMIT) {
            return historyComponents.take(COMPONENT_SEARCH_LIMIT)
        }
        val libraryItems = withContext(ioDispatcher) { foodDefaults.lookup(normalized) }
        return mergeWithLibrary(historyComponents, libraryItems, COMPONENT_SEARCH_LIMIT)
    }

    private suspend fun historyComponents(normalized: String, limit: Int): List<MealComponent> =
        meals.searchComponents(normalized, limit)
            .distinctBy { nameKey(it.name) }
            .map { component -> component.copy(macroSource = MacroSource.HISTORY) }

    private fun mergeWithLibrary(
        history: List<MealComponent>,
        libraryItems: List<FoodDefaultItem>,
        limit: Int,
    ): List<MealComponent> {
        val result = history.take(limit).toMutableList()
        val seenNames = result.mapTo(mutableSetOf()) { nameKey(it.name) }
        for (item in libraryItems) {
            if (result.size >= limit) break
            val keys = listOfNotNull(item.name, item.nameRu)
                .map(::nameKey)
                .filter { it.isNotEmpty() }
            if (item.name.isNotBlank() && keys.isNotEmpty() && keys.none { it in seenNames }) {
                result += item.toLibraryComponent()
                seenNames += keys
            }
        }
        return result
    }

    private fun FoodDefaultItem.toLibraryComponent(): MealComponent = MealComponent(
        name = displayName(),
        naturalUnit = naturalUnit,
        unitCount = if (naturalUnit == NaturalUnit.G) GRAMS_BASE_COUNT else 1.0,
        macrosPerUnit = Macronutrients(
            carbsGrams = carbsPerUnitGrams,
            proteinGrams = proteinPerUnitGrams,
            fatGrams = fatPerUnitGrams,
        ),
        gramsPerUnit = unitGrams,
        texture = texture,
        macroSource = MacroSource.LIBRARY,
    )

    private fun FoodDefaultItem.displayName(): String =
        nameRu?.takeIf { appLanguage() == RUSSIAN && it.isNotBlank() } ?: name

    private fun nameKey(name: String): String = name.trim().lowercase()

    private companion object {
        const val MIN_QUERY_LENGTH = 2
        const val SUGGESTION_LIMIT = 3
        const val MEAL_DEDUP_FACTOR = 5
        const val COMPONENT_SEARCH_LIMIT = 5
        const val RUSSIAN = "ru"
        const val GRAMS_BASE_COUNT = 100.0
    }
}
