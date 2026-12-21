package com.ddiary.insights

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

/** Typed values the app formats into an alert; never display text (docs/specs/0007-insights.md §6). */
sealed interface AlertParams {
    /**
     * The newest reading outside [bound] of the target range; [persistentMinutes] is set only on the
     * persistent low alarm and counts the minutes the outside run has lasted.
     */
    data class Threshold(
        val current: GlucoseValue,
        val status: GlucosePlausibilityStatus,
        val readingUtcEpochMs: Long,
        val bound: GlucoseValue,
        val persistentMinutes: Int? = null,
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
