package com.ddiary.ui.full.analytics

import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.ObservePeriodMetricsUseCase
import com.ddiary.insights.PeriodMetrics
import kotlinx.coroutines.flow.Flow

/** [AnalyticsSource] over the `:insights` use cases; the shell builds it (T11.12). */
class InsightsAnalyticsSource(private val periodMetrics: ObservePeriodMetricsUseCase) : AnalyticsSource {
    override fun metrics(): Flow<PeriodMetrics> = periodMetrics()

    override fun refresh() = periodMetrics.refresh()

    override suspend fun selectPeriod(period: AnalyticsPeriod) = periodMetrics.selectPeriod(period)
}
