package com.ddiary.diary

import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord

/**
 * Suggestions for the meal description field (docs/specs/0004-diary.md): [meals] are past meals
 * with components, newest first and distinct by text; [components] are past components (macro
 * source `HISTORY`) followed by food-library items (macro source `LIBRARY`), deduplicated by name.
 * A meal pick copies the record's components, portion factor, and duration.
 */
data class MealSuggestions(
    val meals: List<MealRecord>,
    val components: List<MealComponent>,
)
