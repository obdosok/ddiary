package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealDuration

/**
 * Editable draft of a repeated meal at the current [eventTime]. Per-unit macros are nullable because
 * a source that did not report protein or fat leaves them empty for the user to fill in, never `0 g`
 * (docs/specs/0004-diary.md, D147, D153). It carries no id (the log call assigns it), no photo and no
 * portion factor: the amounts already include the saved meal's (D454).
 */
data class RepeatMealDraft(
    val text: String,
    val eventTime: EventTime,
    val components: List<RepeatComponent>,
    val duration: MealDuration?,
)
