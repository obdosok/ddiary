package com.ddiary.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.chart.ChartActivityCallbacks
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.ChartNavigationCallbacks
import com.ddiary.ui.chart.ChartRecordRef
import com.ddiary.ui.screen.chart.ChartNavigationAction
import com.ddiary.ui.screen.chart.ChartScreenActions
import com.ddiary.ui.screen.chart.ChartViewModel

/** Wires the chart state holder to the range bar, canvas gestures, minimap, and date picker. */
fun chartScreenActions(viewModel: ChartViewModel): ChartScreenActions = ChartScreenActions(
    onSpanSelected = viewModel::selectSpan,
    onNow = viewModel::onNow,
    onMinimapTap = viewModel::onMinimapTap,
    onJumpToDate = { viewModel.onChartNavigation(ChartNavigationAction.DatePickerVisibilityChanged(true)) },
    onDatePickerDismissed = { viewModel.onChartNavigation(ChartNavigationAction.DatePickerVisibilityChanged(false)) },
    onDateSelected = { viewModel.onChartNavigation(ChartNavigationAction.DateSelected(it)) },
    onRetryLoad = viewModel::onRetryLoad,
    onForecastHeadroom = { viewModel.onChartNavigation(ChartNavigationAction.ForecastHeadroomChanged(it)) },
    navigation = ChartNavigationCallbacks(
        onPan = viewModel::onPan,
        onZoom = viewModel::onZoom,
        onEarlier = {
            viewModel.state.value.viewport?.let { viewport -> viewModel.onPan(-viewport.spanMillis) }
        },
        onLater = {
            viewModel.state.value.viewport?.let { viewport -> viewModel.onPan(viewport.spanMillis) }
        },
    ),
)

/** Collects the shared chart state holder for the Home chart card. */
@Composable
fun rememberHomeChart(
    viewModel: ChartViewModel,
    display: ChartDisplay,
    onFullscreen: () -> Unit,
    onOpenRecord: (ChartRecordRef) -> Unit = {},
    activity: ChartActivityCallbacks = ChartActivityCallbacks(),
): HomeChart {
    val state by viewModel.state.collectAsStateWithLifecycle()
    return HomeChart(
        state = state,
        actions = chartScreenActions(viewModel),
        display = display,
        onFullscreen = onFullscreen,
        onOpenRecord = onOpenRecord,
        activity = activity,
    )
}
