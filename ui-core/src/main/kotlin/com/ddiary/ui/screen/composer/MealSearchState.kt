package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord

/** The meal search page: open flag, typed text, and the results of the latest finished query (UI spec 0003 2a). */
data class MealSearchState(
    val open: Boolean = false,
    val query: String = "",
    val meals: List<MealRecord> = emptyList(),
    val components: List<MealComponent> = emptyList(),
    val resultsQuery: String = "",
)
