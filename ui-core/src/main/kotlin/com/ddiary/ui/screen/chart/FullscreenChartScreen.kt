package com.ddiary.ui.screen.chart

import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.chart.ChartActivityCallbacks
import com.ddiary.ui.chart.ChartCanvasRequest
import com.ddiary.ui.chart.ChartCanvasState
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartMinimapState
import com.ddiary.ui.chart.ChartOpenCallbacks
import com.ddiary.ui.chart.ChartRangeBarActions
import com.ddiary.ui.chart.ChartRecordRef
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.chart.chartCanvas
import com.ddiary.ui.chart.chartDatePickerDialog
import com.ddiary.ui.chart.chartMinimap
import com.ddiary.ui.chart.chartRangeBar
import com.ddiary.ui.chart.chartReadout
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import kotlin.math.abs

private const val LOADING_BAR_HEIGHT_DP = 4

internal data class FullscreenChartRequest(
    val state: ChartUiState,
    val actions: ChartScreenActions,
    val display: ChartDisplay,
    val slots: ChartSlots,
    val onOpenSources: (() -> Unit)?,
    val onOpenRecord: (ChartRecordRef) -> Unit,
    val activity: ChartActivityCallbacks = ChartActivityCallbacks(),
)

/**
 * Fullscreen chart (UI spec 0006): the chart alone with system bars hidden, the same chips,
 * readout, minimap, loading bar, day-load error, and date picker; route wiring belongs to T11.10.
 */
@Composable
fun fullscreenChartScreen(
    state: ChartUiState,
    actions: ChartScreenActions,
    display: ChartDisplay,
    slots: ChartSlots = ChartSlots(),
    callbacks: ChartOpenCallbacks = ChartOpenCallbacks(),
) {
    fullscreenChart(
        FullscreenChartRequest(
            state,
            actions,
            display,
            slots,
            callbacks.onOpenSources,
            callbacks.onOpenRecord,
            callbacks.activity,
        ),
    )
}

@Composable
internal fun fullscreenChart(request: FullscreenChartRequest) {
    val state = request.state
    val actions = request.actions
    val display = request.display
    hideSystemBarsWhileVisible()
    val headroomMs = request.slots.forecast?.extendMs ?: 0L
    LaunchedEffect(headroomMs) { actions.onForecastHeadroom(headroomMs) }
    val viewport = state.viewport ?: return
    val content = ChartCanvasState(
        points = state.points,
        viewport = viewport,
        span = canvasSpan(viewport, state.span),
        formatting = display.formatting,
        offsetSecondsAt = display.offsetSecondsAt,
        emptyState = state.emptyState,
        events = state.events,
        activity = state.activity,
        sleep = state.sleep,
        awayFromLiveEnd = !state.followingNow,
    )
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = DdiaryColors.from(MaterialTheme.colorScheme).screenBackground,
    ) {
        fullscreenChartContent(request, content)
    }
    if (state.navigation.datePickerVisible) {
        val today = display.today()
        chartDatePickerDialog(
            initialDate = today,
            today = today,
            onDateSelected = actions.onDateSelected,
            onDismiss = actions.onDatePickerDismissed,
        )
    }
}

@Composable
private fun fullscreenChartContent(request: FullscreenChartRequest, content: ChartCanvasState) {
    val (state, actions) = request
    val viewport = state.viewport ?: return
    val loadedRange = state.navigation.loadedRange ?: ChartLoadedRange(viewport.startUtcMs, viewport.endUtcMs)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(DdiaryDimensions.screenPadding),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        chartRangeBar(
            selectedSpan = state.span,
            actions = ChartRangeBarActions(
                onSpanSelected = actions.onSpanSelected,
                onNow = actions.onNow,
                onJumpToDate = actions.onJumpToDate,
            ),
        )
        if (state.isLoadingDay) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = LOADING_BAR_HEIGHT_DP.dp),
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            chartCanvas(
                ChartCanvasRequest(
                    content, Modifier.matchParentSize(), request.slots,
                    request.onOpenSources, actions.navigation, request.onOpenRecord, request.activity,
                ),
            )
            // UI spec 0006: with no data source the chart shows the Sources action; the readout's
            // full-size gesture layer must not cover it.
            if (content.emptyState != ChartEmptyState.NO_DATA_SOURCE) {
                chartReadout(
                    content = content,
                    modifier = Modifier.matchParentSize(),
                    navigation = actions.navigation,
                    onOpenRecord = request.onOpenRecord,
                    activity = request.activity,
                )
            }
            if (state.loadError) {
                chartDayLoadError(onRetry = actions.onRetryLoad)
            }
        }
        request.slots.forecast?.controls?.invoke()
        request.slots.forecast?.caption?.invoke()
        fullscreenChartMinimap(state, viewport, loadedRange, actions, request)
    }
}

@Composable
private fun fullscreenChartMinimap(
    state: ChartUiState,
    viewport: ChartViewport,
    loadedRange: ChartLoadedRange,
    actions: ChartScreenActions,
    request: FullscreenChartRequest,
) {
    chartMinimap(
        state = ChartMinimapState(
            points = state.points,
            viewport = viewport,
            loadedFromUtcMs = loadedRange.fromUtcMs,
            loadedToUtcMs = loadedRange.toUtcMs,
            formatting = request.display.formatting,
            offsetSecondsAt = request.display.offsetSecondsAt,
            events = state.events,
        ),
        onTap = actions.onMinimapTap,
        onPan = actions.navigation.onPan,
        lineStyle = request.slots.lineStyle,
    )
}

@Composable
private fun hideSystemBarsWhileVisible() {
    val view = LocalView.current
    DisposableEffect(view) {
        val restore = hideSystemBars(view)
        onDispose { restore() }
    }
}

internal fun hideSystemBars(view: View): () -> Unit {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val controller = view.windowInsetsController
        if (controller != null) {
            controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsets.Type.systemBars())
            return { controller.show(WindowInsets.Type.systemBars()) }
        }
    }
    val previous = view.systemUiVisibility
    view.systemUiVisibility = previous or
        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
        View.SYSTEM_UI_FLAG_FULLSCREEN or
        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    return { view.systemUiVisibility = previous }
}

@Composable
private fun BoxScope.chartDayLoadError(onRetry: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(
        modifier = Modifier
            .align(Alignment.Center)
            .fillMaxWidth()
            .padding(DdiaryDimensions.space4)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
        ) {
            Column(
                modifier = Modifier.padding(DdiaryDimensions.space4),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            ) {
                Text(
                    text = stringResource(R.string.chart_day_load_error),
                    style = typography.body,
                    color = colors.glucoseValue,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onRetry,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                ) {
                    Text(text = stringResource(R.string.common_retry))
                }
            }
        }
    }
}

private fun canvasSpan(viewport: ChartViewport, chip: ChartSpan?): ChartSpan =
    chip ?: ChartSpan.entries.minBy { abs(it.millis - viewport.spanMillis) }
