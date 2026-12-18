package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord

/** Description suggestions with the trimmed query they belong to, so a stale list is never shown (UI spec 0003). */
data class MealSuggestionsState(
    val query: String = "",
    val meals: List<MealRecord> = emptyList(),
    val components: List<MealComponent> = emptyList(),
) {
    val isEmpty: Boolean
        get() = meals.isEmpty() && components.isEmpty()
}
