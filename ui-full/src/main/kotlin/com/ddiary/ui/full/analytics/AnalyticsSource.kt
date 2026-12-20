package com.ddiary.ui.full.analytics

import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.PeriodMetrics
import kotlinx.coroutines.flow.Flow

/**
 * What the Analytics screen needs from `:insights` (docs/specs/ui/0008-level-b-analytics-and-alerts.md
 * section 3). The use case needs a `GlucoseRepository` from `:diary`, which `:ui-full` does not
 * depend on, so the ViewModel is tested against this port.
 */
interface AnalyticsSource {
    fun metrics(): Flow<PeriodMetrics>

    fun refresh()

    suspend fun selectPeriod(period: AnalyticsPeriod)
}
