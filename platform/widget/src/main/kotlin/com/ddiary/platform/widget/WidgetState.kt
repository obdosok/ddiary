package com.ddiary.platform.widget

import com.ddiary.diary.GlucoseReading
import com.ddiary.ui.reading.LatestReadingSummary
import com.ddiary.ui.reading.ReadingSummaryDisplay
import com.ddiary.ui.reading.summarizeLatestReading
import com.ddiary.ui.screen.home.HomeHeaderFreshness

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

private fun WidgetState.Content.isFresh() = summary.freshness == HomeHeaderFreshness.FRESH

/** The source arrow, or the app-computed one only when the source sent none and the reading is fresh. */
internal fun WidgetState.Content.displayedArrow(): String? =
    summary.arrowText ?: extension.appArrowText.takeIf { isFresh() }

internal fun WidgetState.Content.displayedDelta(): String? = extension.deltaText.takeIf { isFresh() }

/**
 * The spoken label: the header description, then the range state and "app-computed" when fresh, the forecast
 * caption while the forecast is drawn and the insulin line.
 */
internal fun WidgetState.Content.spokenDescription(headerDescription: String): String =
    listOfNotNull(
        headerDescription,
        extension.spokenSuffix.takeIf { isFresh() },
        drawnForecast()?.caption,
        extension.extraText,
    ).joinToString(", ")

/** The forecast to draw: only for a fresh reading and at least one point (UI spec 0015 section 2). */
internal fun WidgetState.Content.drawnForecast(): WidgetForecast? =
    extension.forecast?.takeIf { isFresh() && it.points.isNotEmpty() }

/** The footer text that replaces the source label while the forecast is drawn, shorter on a narrow widget. */
internal fun WidgetState.Content.footerCaption(narrow: Boolean): String? =
    drawnForecast()?.let { if (narrow) it.shortCaption else it.caption }
