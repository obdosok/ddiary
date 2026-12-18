package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord

/** The inline search: field focus, typed text, and the results of the latest finished query (UI spec 0003 2a). */
data class MealSearchState(
    val focused: Boolean = false,
    val query: String = "",
    val meals: List<MealRecord> = emptyList(),
    val components: List<MealComponent> = emptyList(),
    val resultsQuery: String = "",
) {
    /** The results replace the chips and the rest of the form while the field is focused or has text. */
    val active: Boolean
        get() = focused || query.isNotEmpty()
}
