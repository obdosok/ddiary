package com.ddiary.ui.screen.chart

import com.ddiary.ui.chart.ChartNavigationCallbacks
import com.ddiary.ui.chart.ChartSpan
import java.time.LocalDate

/** User callbacks of the chart screen; [onForecastHeadroom] gets the forecast slot's headroom (UI spec 0006). */
data class ChartScreenActions(
    val onSpanSelected: (ChartSpan) -> Unit,
    val onNow: () -> Unit,
    val onMinimapTap: (Long) -> Unit,
    val onJumpToDate: () -> Unit,
    val onDatePickerDismissed: () -> Unit,
    val onDateSelected: (LocalDate) -> Unit,
    val onRetryLoad: () -> Unit,
    val navigation: ChartNavigationCallbacks = ChartNavigationCallbacks(),
    val onForecastHeadroom: (Long) -> Unit = {},
)
