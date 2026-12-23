package com.ddiary.ui.screen.composer

import com.ddiary.mealai.MealConfidence

/**
 * One draft version: its component drafts, the model's confidence and assumptions, and the turn that produced it.
 * A [requestHash] of null marks AI rows of a saved or picked meal as the first turn sent them (UI spec 0003
 * section 2a): no request, no draft head.
 */
data class MealAiVersion(
    val drafts: List<MealComponentDraft>,
    val confidence: MealConfidence,
    val notes: String,
    val turn: String?,
    val requestHash: String?,
) {
    val isSavedRows: Boolean get() = requestHash == null
}
