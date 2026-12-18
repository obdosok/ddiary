package com.ddiary.ui.screen.composer

import com.ddiary.diary.PhotoRef

/**
 * One request: the typed [text], the meal [photos] (read from the store when the request goes out), and for a
 * refinement the current AI rows and the user's [clarification].
 */
internal data class MealAiTurn(
    val text: String,
    val photos: List<PhotoRef> = emptyList(),
    val previousDrafts: List<MealComponentDraft>? = null,
    val clarification: String? = null,
) {
    val isRefinement: Boolean get() = previousDrafts != null
}
