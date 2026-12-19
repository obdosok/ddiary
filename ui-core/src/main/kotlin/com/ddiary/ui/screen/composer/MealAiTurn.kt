package com.ddiary.ui.screen.composer

import com.ddiary.diary.PhotoRef

/** The re-encoded JPEG of a nutrition-table photo, kept in memory only until the request goes out (T04.34). */
internal class LabelPhoto(val jpeg: ByteArray) {
    override fun toString(): String = "LabelPhoto"
}

/**
 * One request: the typed [text], the meal [photos] (read from the store when the request goes out), and for a
 * refinement the current AI rows and the user's [clarification]. A [label] turn carries only that photo.
 */
internal data class MealAiTurn(
    val text: String,
    val photos: List<PhotoRef> = emptyList(),
    val previousDrafts: List<MealComponentDraft>? = null,
    val clarification: String? = null,
    val label: LabelPhoto? = null,
) {
    val isRefinement: Boolean get() = previousDrafts != null
}
