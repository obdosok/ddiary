package com.ddiary.diary

/** The chip name: the meal text, else the component names joined with `, `; empty when the meal has neither. */
fun MealReading.chipName(): String =
    meal.text.trim().ifEmpty { meal.components.joinToString(", ") { it.name } }

private const val KEY_SEPARATOR = "\u0000"

/** The distinct key of a meal: lower-cased text plus component names; shared by the chips and Recent rows. */
internal fun MealReading.distinctKey(): String =
    meal.text.trim().lowercase() + KEY_SEPARATOR + meal.components.joinToString(KEY_SEPARATOR) {
        it.name.trim().lowercase()
    }
