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

/** The editor of a meal saved without components (D182): its title is the name and pre-fills the search field. */
internal fun MealFormUiState.isTitleOnlyEditor(): Boolean =
    components.isEmpty() && openingComponents.isEmpty() && openingDescription.isNotBlank()

/**
 * The sheet shows only the title row, the field and the results (UI spec 0003 section 2a, T10.86). A title-only
 * editor's pre-filled field is not a search until it is focused or retyped, so its name row and Save stay reachable.
 */
internal fun MealFormUiState.searchScreen(): Boolean =
    search.active && !(ai.inFlight && !ai.refining) &&
        !(isTitleOnlyEditor() && !search.focused && search.query == description)
