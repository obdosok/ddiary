package com.ddiary.platform.widget

import com.ddiary.diary.GlucoseReading
import com.ddiary.ui.reading.LatestReadingSummary
import com.ddiary.ui.reading.ReadingSummaryDisplay
import com.ddiary.ui.reading.summarizeLatestReading

/** What the widget shows; the stale and no-data states live in [LatestReadingSummary.freshness]. */
sealed interface WidgetState {
    /** No reading yet (UI spec 0015 section 3, Empty). */
    data object Empty : WidgetState

    data class Content(
        val summary: LatestReadingSummary,
        val readings: List<GlucoseReading>,
        val nowMs: Long,
        val extension: WidgetExtension,
    ) : WidgetState
}

fun buildWidgetState(
    latest: GlucoseReading?,
    recent: List<GlucoseReading>,
    nowMs: Long,
    display: ReadingSummaryDisplay,
    extension: WidgetExtension = WidgetExtension.EMPTY,
): WidgetState =
    if (latest == null) {
        WidgetState.Empty
    } else {
        WidgetState.Content(summarizeLatestReading(latest, nowMs, display), recent, nowMs, extension)
    }
