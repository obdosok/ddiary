package com.ddiary.diary

import com.ddiary.domain.EventTime

/**
 * One row of the meal form's "Repeat" list: a ready meal. [carbsGrams] is null when unknown; [draft] is what a tap
 * puts into the form; [eventTime] is when the meal was last eaten, null for a favourite (docs/specs/0004-diary.md).
 */
data class QuickMeal(
    val name: String,
    val carbsGrams: Double?,
    val reason: QuickMealReason,
    val eventTime: EventTime?,
    val draft: RepeatMealDraft,
)
