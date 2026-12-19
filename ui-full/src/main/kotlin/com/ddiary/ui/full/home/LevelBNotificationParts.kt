package com.ddiary.ui.full.home

import com.ddiary.ui.reading.LatestReadingSummary
import com.ddiary.ui.screen.home.HomeHeaderFreshness

/** The summary the notification title is built from, and the range text that replaces the source line. */
data class LevelBNotificationParts(val summary: LatestReadingSummary, val rangeText: String?)

/**
 * The Level B items of the notification for a fresh reading (UI spec 0015 section 2): the signed
 * delta after the arrow, the app arrow only when the source sent none, and the range text. Stale
 * and no-data summaries, and a missing [glance], stay as in Level A.
 */
fun levelBNotificationParts(summary: LatestReadingSummary, glance: LevelBGlance?): LevelBNotificationParts {
    if (glance == null || summary.freshness != HomeHeaderFreshness.FRESH) {
        return LevelBNotificationParts(summary, null)
    }
    val arrow = listOfNotNull(summary.arrowText ?: glance.appArrowText, glance.deltaText)
        .joinToString(" ")
        .ifEmpty { null }
    return LevelBNotificationParts(summary.copy(arrowText = arrow), glance.rangeText)
}
