package com.ddiary.ui.full.analytics

import com.ddiary.insights.AnalyticsPeriod

/** What the Analytics screen reports: a period chip and Retry of the metrics. */
class AnalyticsActions(
    val onPeriodSelected: (AnalyticsPeriod) -> Unit,
    val onRetry: () -> Unit,
)
