package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MealComponent

/** The "+ Component" search field: open flag, typed text, and the results of the latest finished query. */
data class ComponentSearchState(
    val open: Boolean = false,
    val query: String = "",
    val results: List<MealComponent> = emptyList(),
    val resultsQuery: String = "",
)
