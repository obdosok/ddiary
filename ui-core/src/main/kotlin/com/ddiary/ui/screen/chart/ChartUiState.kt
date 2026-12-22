package com.ddiary.ui.screen.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.chart.ChartActivityData
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartNavigationState
import com.ddiary.ui.chart.ChartEvent
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.chart.ChartSleepData
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport

/**
 * Immutable chart state; only Kotlin/domain values so the state holder stays JVM-testable. [forecastHeadroomMs] is the
 * forecast slot's future headroom: the live window and the default loaded range end that long after now (UI spec 0006).
 */
data class ChartUiState(
    val span: ChartSpan? = ChartSpan.SIX_HOURS,
    val viewport: ChartViewport? = null,
    val followingNow: Boolean = true,
    val displayUnit: DisplayUnit = DisplayUnit.MG_DL,
    val points: List<ChartPoint> = emptyList(),
    val events: List<ChartEvent> = emptyList(),
    val activity: ChartActivityData = ChartActivityData(),
    val sleep: ChartSleepData = ChartSleepData(),
    val emptyState: ChartEmptyState? = null,
    val isLoading: Boolean = true,
    val isLoadingDay: Boolean = false,
    val loadError: Boolean = false,
    val navigation: ChartNavigationState = ChartNavigationState(),
    val forecastHeadroomMs: Long = 0L,
)
