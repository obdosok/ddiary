package com.ddiary.diary

import com.ddiary.domain.glucose.GlucosePlausibilityStatus

/**
 * Slim glucose carrier for period analytics: event instant, its own UTC offset, stored value and status,
 * without provenance or ids (docs/specs/0004-diary.md, period sample read).
 */
data class GlucoseSample(
    val utcEpochMs: Long,
    val utcOffsetSec: Int,
    val mgDl: Double,
    val status: GlucosePlausibilityStatus,
)
