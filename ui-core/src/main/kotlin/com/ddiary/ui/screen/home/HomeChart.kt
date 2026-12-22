package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.chart.ChartActivityCallbacks
import com.ddiary.ui.chart.ChartCanvasState
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.chartCanvasMinHeightDp
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartMinimapState
import com.ddiary.ui.chart.ChartOpenCallbacks
import com.ddiary.ui.chart.ChartRangeBarActions
import com.ddiary.ui.chart.ChartRecordRef
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.chart.chartDatePickerDialog
import com.ddiary.ui.chart.chartMinimap
import com.ddiary.ui.chart.chartRangeBar
import com.ddiary.ui.chart.chartReadout
import com.ddiary.ui.chart.glucoseChartCanvas
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.screen.chart.ChartScreenActions
import com.ddiary.ui.screen.chart.ChartUiState
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import kotlin.math.abs

private const val LOADING_BAR_HEIGHT_DP = 4
internal const val HOME_CHART_MIN_HEIGHT_DP = 160

/** Render inputs of the Home chart card: the chart state holder's state, actions, and display. */
data class HomeChart(
    val state: ChartUiState,
    val actions: ChartScreenActions,
    val display: ChartDisplay,
    val onFullscreen: () -> Unit,
    val onOpenRecord: (ChartRecordRef) -> Unit = {},
    val activity: ChartActivityCallbacks = ChartActivityCallbacks(),
)

/**
 * Home chart card (UI spec 0006, 0013): range chips with Now, Jump to date, and Fullscreen, the
 * chart with its readout and day-load states, and the minimap; replaces the latest records.
 */
@Composable
fun homeChartCard(
    chart: HomeChart,
    slots: ChartSlots,
    onOpenSources: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val cardSlots = slots.forHome()
    val headroomMs = cardSlots.forecast?.extendMs ?: 0L
    LaunchedEffect(headroomMs) { chart.actions.onForecastHeadroom(headroomMs) }
    val state = chart.state
    val viewport = state.viewport ?: return
    val content = ChartCanvasState(
        points = state.points,
        viewport = viewport,
        span = canvasSpan(viewport, state.span),
        formatting = chart.display.formatting,
        offsetSecondsAt = chart.display.offsetSecondsAt,
        emptyState = state.emptyState,
        events = state.events,
        activity = state.activity,
        awayFromLiveEnd = !state.followingNow,
    )
    val bandPresent = !content.activity.isEmpty
    val loadedRange = state.navigation.loadedRange
        ?: ChartLoadedRange(viewport.startUtcMs, viewport.endUtcMs)
    homeCard(modifier = modifier.fillMaxWidth()) {
        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = HomeCardPadding.calculateTopPadding()),
            content = {
                homeChartTop(state, chart, cardSlots.forecast?.iconRowControl)
                homeChartCanvas(
                    chart = chart,
                    content = content,
                    slots = cardSlots,
                    onOpenSources = onOpenSources,
                )
                chartMinimap(
                    state = ChartMinimapState(
                        points = state.points,
                        viewport = viewport,
                        loadedFromUtcMs = loadedRange.fromUtcMs,
                        loadedToUtcMs = loadedRange.toUtcMs,
                        formatting = chart.display.formatting,
                        offsetSecondsAt = chart.display.offsetSecondsAt,
                        events = state.events,
                    ),
                    onTap = chart.actions.onMinimapTap,
                    onPan = chart.actions.navigation.onPan,
                    lineStyle = cardSlots.lineStyle,
                    modifier = Modifier.padding(horizontal = DdiaryDimensions.space3),
                )
                // A separate child, so its height is added to the card's fixed height and never taken from the plot.
                cardSlots.forecast?.caption?.let { caption ->
                    Box(Modifier.padding(horizontal = DdiaryDimensions.space3)) { caption() }
                }
            },
        ) { measurables, constraints ->
            measureChartCardLayout(measurables, constraints, bandPresent)
        }
    }
    homeChartDatePicker(chart)
}

@Composable
private fun homeChartTop(state: ChartUiState, chart: HomeChart, leading: (@Composable () -> Unit)?) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        chartRangeBar(
            selectedSpan = state.span,
            actions = ChartRangeBarActions(
                onNow = chart.actions.onNow,
                onJumpToDate = chart.actions.onJumpToDate,
                onFullscreen = chart.onFullscreen,
                leading = leading,
            ),
        )
        if (state.isLoadingDay) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DdiaryDimensions.space3)
                    .heightIn(min = LOADING_BAR_HEIGHT_DP.dp),
            )
        }
    }
}

private fun MeasureScope.measureChartCardLayout(
    measurables: List<Measurable>,
    constraints: Constraints,
    bandPresent: Boolean,
): MeasureResult {
    val width = constraints.maxWidth
    val gap = DdiaryDimensions.space2.roundToPx()
    val top = measurables[0].measure(Constraints(minWidth = width, maxWidth = width))
    val minimap = measurables[2].measure(Constraints(minWidth = width, maxWidth = width))
    val caption = measurables.getOrNull(CAPTION_CHILD_INDEX)?.measure(Constraints(minWidth = width, maxWidth = width))
    val captionHeight = caption?.height ?: 0
    val canvasMinHeight = chartCanvasMinHeightDp(bandPresent).dp.roundToPx()
    val fixedHeight = top.height + gap + gap + minimap.height + captionHeight
    val naturalHeight = fixedHeight + canvasMinHeight
    val maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE
    val cardHeight = maxOf(constraints.minHeight, naturalHeight).coerceAtMost(maxHeight)
    val canvasHeight = maxOf(canvasMinHeight, cardHeight - fixedHeight)
    val canvas = measurables[1].measure(
        Constraints(
            minWidth = width,
            maxWidth = width,
            minHeight = canvasHeight,
            maxHeight = canvasHeight,
        ),
    )
    val height = maxOf(cardHeight, top.height + gap + canvas.height + captionHeight + gap + minimap.height)
    return layout(width, height) {
        top.placeRelative(0, 0)
        canvas.placeRelative(0, top.height + gap)
        caption?.placeRelative(0, top.height + gap + canvas.height)
        minimap.placeRelative(0, top.height + gap + canvas.height + captionHeight + gap)
    }
}

@Composable
private fun homeChartDatePicker(chart: HomeChart) {
    if (!chart.state.navigation.datePickerVisible) return
    val today = chart.display.today()
    chartDatePickerDialog(
        initialDate = today,
        today = today,
        onDateSelected = chart.actions.onDateSelected,
        onDismiss = chart.actions.onDatePickerDismissed,
    )
}

@Composable
private fun homeChartCanvas(
    chart: HomeChart,
    content: ChartCanvasState,
    slots: ChartSlots,
    onOpenSources: (() -> Unit)?,
) {
    homeChartCanvasBox(chart, content, slots, onOpenSources, Modifier)
}

@Composable
private fun homeChartCanvasBox(
    chart: HomeChart,
    content: ChartCanvasState,
    slots: ChartSlots,
    onOpenSources: (() -> Unit)?,
    modifier: Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = chartCanvasMinHeightDp(!content.activity.isEmpty).dp)
            .padding(horizontal = DdiaryDimensions.space3),
    ) {
        glucoseChartCanvas(
            content = content,
            modifier = Modifier.matchParentSize(),
            slots = slots,
            callbacks = ChartOpenCallbacks(
                onOpenSources = onOpenSources,
                onOpenRecord = chart.onOpenRecord,
                activity = chart.activity,
            ),
            navigation = chart.actions.navigation,
        )
        if (content.emptyState != ChartEmptyState.NO_DATA_SOURCE) {
            chartReadout(
                content = content,
                modifier = Modifier.matchParentSize(),
                navigation = chart.actions.navigation,
                onOpenRecord = chart.onOpenRecord,
                activity = chart.activity,
            )
        }
        if (chart.state.loadError) {
            homeChartDayLoadError(onRetry = chart.actions.onRetryLoad)
        }
    }
}

@Composable
private fun BoxScope.homeChartDayLoadError(onRetry: () -> Unit) {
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

/** Index of the optional forecast caption among the card layout's children (after top, canvas, minimap). */
private const val CAPTION_CHILD_INDEX = 3
