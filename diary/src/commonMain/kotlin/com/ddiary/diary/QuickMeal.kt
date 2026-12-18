package com.ddiary.diary

/**
 * One chip of the meal form's "Usually at this time" block: a ready meal. [carbsGrams] is null when unknown;
 * [draft] is what a tap puts into the form (docs/specs/0004-diary.md).
 */
data class QuickMeal(
    val name: String,
    val carbsGrams: Double?,
    val isFavourite: Boolean,
    val draft: RepeatMealDraft,
)
