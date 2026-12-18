package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration

/**
 * Editable fields of a manual meal: description, event time, components, whole-meal portion factor,
 * duration, and up to [MAX_MEAL_PHOTOS] private photos in capture order; identity and provenance stay
 * with the stored record. On edit, null [photos] keeps the stored list, a list replaces it and an empty
 * list clears it; `log` stores the list, null meaning none. More than [MAX_MEAL_PHOTOS] photos or a
 * duplicate is rejected (docs/specs/0004-diary.md).
 */
data class MealEntryInput(
    val text: String,
    val eventTime: EventTime,
    val components: List<MealComponent>,
    val portionFactor: Double = 1.0,
    val duration: MealDuration? = null,
    val photos: List<PhotoRef>? = null,
) {
    init {
        require((photos?.size ?: 0) <= MAX_MEAL_PHOTOS) { "A meal keeps at most $MAX_MEAL_PHOTOS photos" }
        require(photos == null || photos.distinct().size == photos.size) { "A meal photo is listed once" }
    }
}
