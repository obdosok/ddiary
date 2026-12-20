package com.ddiary.ui.screen.composer

import com.ddiary.mealai.MealConfidence

/**
 * One draft version: its component drafts, the model's confidence and assumptions, and the turn that produced it.
 * A [requestHash] of null marks the AI rows a saved meal opened with in the editor (T04.45): no request, no draft head.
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
