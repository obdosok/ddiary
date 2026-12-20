package com.ddiary.insights

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

/** Typed values the app formats into an alert; never display text (docs/specs/0007-insights.md §5). */
sealed interface AlertParams {
    /** The newest reading outside [bound] of the target range. */
    data class Threshold(
        val current: GlucoseValue,
        val status: GlucosePlausibilityStatus,
        val readingUtcEpochMs: Long,
        val bound: GlucoseValue,
    ) : AlertParams {
        override fun toString(): String = "Threshold(redacted)"
    }

    /** The newest reading is [minutesWithoutData] old. */
    data class NoData(
        val lastReadingUtcEpochMs: Long,
        val minutesWithoutData: Long,
    ) : AlertParams {
        override fun toString(): String = "NoData(redacted)"
    }
}
