package com.ddiary.ui.screen.composer

/** One request: the typed [text], and for a refinement the current AI rows and the user's [clarification]. */
internal data class MealAiTurn(
    val text: String,
    val previousDrafts: List<MealComponentDraft>? = null,
    val clarification: String? = null,
) {
    val isRefinement: Boolean get() = previousDrafts != null
}
