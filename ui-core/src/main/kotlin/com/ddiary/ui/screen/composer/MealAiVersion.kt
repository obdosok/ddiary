package com.ddiary.ui.screen.composer

import com.ddiary.mealai.MealConfidence

/** One draft version: its component drafts, the model's confidence and assumptions, and the turn that produced it. */
data class MealAiVersion(
    val drafts: List<MealComponentDraft>,
    val confidence: MealConfidence,
    val notes: String,
    val turn: String?,
    val requestHash: String,
)
