package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration

/**
 * Editable fields of a manual meal: description, event time, components, whole-meal portion factor,
 * duration, and an optional private photo; identity and provenance stay with the stored record. On edit,
 * a null [photoRef] keeps the stored photo, a set one replaces it, and [removePhoto] clears it (both
 * together are rejected); `log` ignores [removePhoto] (docs/specs/0004-diary.md).
 */
data class MealEntryInput(
    val text: String,
    val eventTime: EventTime,
    val components: List<MealComponent>,
    val portionFactor: Double = 1.0,
    val duration: MealDuration? = null,
    val photoRef: PhotoRef? = null,
    val removePhoto: Boolean = false,
) {
    init {
        require(!(removePhoto && photoRef != null)) { "removePhoto and photoRef are mutually exclusive" }
    }
}
