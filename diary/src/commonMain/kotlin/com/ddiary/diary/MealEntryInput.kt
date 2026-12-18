package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration

/**
 * Editable fields of a manual meal: description, event time, components, whole-meal portion factor,
 * duration, and an optional private photo (null on edit removes it); identity and provenance stay with
 * the stored record (docs/specs/0004-diary.md).
 */
data class MealEntryInput(
    val text: String,
    val eventTime: EventTime,
    val components: List<MealComponent>,
    val portionFactor: Double = 1.0,
    val duration: MealDuration? = null,
    val photoRef: PhotoRef? = null,
)
