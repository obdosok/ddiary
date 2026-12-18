package com.ddiary.diary

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The newest distinct meals for the Recent chips of an empty meal form (UI spec 0003): a bounded read of
 * the latest meals, collapsed by text and component names, newest first (docs/specs/0004-diary.md).
 */
class ObserveRecentMealsUseCase(private val meals: MealRepository) {
    fun observe(): Flow<List<MealReading>> = meals.observeLatestMeals(READ_LIMIT).map { latest ->
        latest.sortedWith(compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id })
            .filter { it.chipName().isNotEmpty() }
            .distinctBy { it.distinctKey() }
            .take(RESULT_LIMIT)
    }

    private fun MealReading.distinctKey(): String =
        meal.text.trim().lowercase() + KEY_SEPARATOR + meal.components.joinToString(KEY_SEPARATOR) {
            it.name.trim().lowercase()
        }

    private companion object {
        const val READ_LIMIT = 60L
        const val RESULT_LIMIT = 4
        const val KEY_SEPARATOR = "\u0000"
    }
}

/** The chip name: the meal text, else the component names joined with `, `; empty when the meal has neither. */
fun MealReading.chipName(): String =
    meal.text.trim().ifEmpty { meal.components.joinToString(", ") { it.name } }
