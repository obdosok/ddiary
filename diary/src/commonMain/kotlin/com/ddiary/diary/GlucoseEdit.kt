package com.ddiary.diary

import com.ddiary.domain.EventTime

/**
 * Editable fields of a saved glucose reading; identity and provenance stay with the stored record
 * (docs/specs/0004-diary.md).
 */
data class GlucoseEdit(
    val mgDl: Double,
    val eventTime: EventTime,
    val outOfRangeConfirmed: Boolean = false,
)
