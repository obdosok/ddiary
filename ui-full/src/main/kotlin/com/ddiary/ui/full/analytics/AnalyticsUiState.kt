package com.ddiary.ui.full.analytics

import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.PeriodMetrics

/**
 * State of the Analytics screen (UI spec 0008 section 3). [metrics] is the last result and stays
 * visible while a newer one is pending or after a failed read.
 */
data class AnalyticsUiState(
    val metrics: PeriodMetrics? = null,
    /** A chip tapped whose result has not arrived yet; `null` follows the result's period. */
    val tappedPeriod: AnalyticsPeriod? = null,
    val error: Boolean = false,
) {
    val selectedPeriod: AnalyticsPeriod
        get() = tappedPeriod ?: metrics?.period ?: AnalyticsPeriod.DEFAULT

    val loading: Boolean
        get() = !error && (metrics == null || tappedPeriod != null)
}
