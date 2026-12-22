package com.ddiary.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTheme
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Drawing-only glucose chart canvas (UI spec 0006 sections 2–3, 7): strands and dots, manual
 * diamonds, grid and axes in the display unit, midnight lines, LO/HI edge labels, the slots
 * background and line style, the empty chart-area states, marker taps, and one TalkBack summary
 * node followed by one node per visible marker.
 */
@Composable
fun glucoseChartCanvas(
    content: ChartCanvasState,
    modifier: Modifier = Modifier,
    slots: ChartSlots = ChartSlots(),
    navigation: ChartNavigationCallbacks = ChartNavigationCallbacks(),
    callbacks: ChartOpenCallbacks = ChartOpenCallbacks(),
) {
    chartCanvas(
        ChartCanvasRequest(
            content,
            modifier,
            slots,
            callbacks.onOpenSources,
            navigation,
            callbacks.onOpenRecord,
            callbacks.activity,
        ),
    )
}

@Composable
internal fun chartCanvas(request: ChartCanvasRequest) {
    val content = request.content
    val modifier = request.modifier
    val slots = request.slots
    val onOpenSources = request.onOpenSources
    val navigation = request.navigation
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val gutters = rememberChartGutters(content)
    val geometry = remember(canvasSize, gutters, content) { chartGeometry(canvasSize, gutters, content) }
    val (summary, accessibilityActions) = chartAccessibility(content, navigation)
    val activity = rememberChartActivityRender(content)
    val sleep = rememberChartSleepRender(content)
    val palette = chartCanvasPalette()
    val dayLabel = chartDayLabel(
        viewport = content.viewport,
        offsetSecondsAt = content.offsetSecondsAt,
        locale = content.formatting.locale,
        rangeTemplate = stringResource(R.string.chart_day_range),
        away = content.awayFromLiveEnd,
    )
    val labels = chartCanvasLabels(colors.glucoseUnit)
    val markers = chartMarkers(content, geometry, chartEventLabels(), labels, density)
    val markerTap = remember { ChartMarkerTapController() }
    val onTap = rememberChartMarkerTapHandler(content, geometry, gutters, markerTap, request.onOpenRecord)
    val panZoomModifier = rememberChartPanZoomModifier(
        viewport = content.viewport,
        gutters = gutters,
        size = canvasSize,
        callbacks = navigation,
        gestures = ChartTapGestures(onTap = onTap),
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CHART_MIN_HEIGHT_DP.dp)
            .defaultMinSize(minHeight = CHART_MIN_HEIGHT_DP.dp)
            .onSizeChanged { canvasSize = it },
    ) {
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .then(panZoomModifier)
                .semantics {
                    contentDescription = summary + activity.summary + sleep.summary
                    if (accessibilityActions.isNotEmpty()) {
                        customActions = accessibilityActions
                    }
                },
        ) {
            val currentGeometry = geometry ?: return@Canvas
            ChartCanvasPainter(
                geometry = currentGeometry,
                gutters = gutters,
                content = content,
                slots = slots,
                visuals = ChartCanvasVisuals(palette, labels, markers, activity.visual, sleep.visual, dayLabel),
            ).paint(this)
        }
        chartMarkerLayer(request, geometry, canvasSize, markerTap)
        content.emptyState?.let { empty ->
            chartEmptyState(empty = empty, onOpenSources = onOpenSources)
        }
    }
}

internal fun chartMarkers(
    content: ChartCanvasState,
    geometry: ChartGeometry?,
    labels: ChartEventLabels,
    canvasLabels: ChartCanvasLabels,
    density: Density,
): List<ChartMarker> = geometry?.let { currentGeometry ->
    ChartMarkers(
        geometry = currentGeometry,
        events = content.events,
        formatting = content.formatting,
        labels = labels,
        labelWidthsPx = chartMarkerLabelWidths(content, currentGeometry, labels, canvasLabels),
        labelPaddingPx = with(density) { MARKER_LABEL_PADDING_DP.dp.toPx() },
    ).markers
}.orEmpty()

private fun chartMarkerLabelWidths(
    content: ChartCanvasState,
    geometry: ChartGeometry,
    labels: ChartEventLabels,
    canvasLabels: ChartCanvasLabels,
): Map<String, Float> {
    if (geometry.viewport.spanMillis > ChartSpan.TWENTY_FOUR_HOURS.millis) return emptyMap()
    val viewport = geometry.viewport
    return content.events
        .filter { it.utcMs in viewport.startUtcMs..viewport.endUtcMs }
        .mapNotNull { event -> chartMarkerLabel(event, content.formatting, labels) }
        .distinct()
        .associateWith { text ->
            canvasLabels.textMeasurer.measure(
                text = text,
                style = canvasLabels.style,
            ).size.width.toFloat()
        }
}

@Composable
private fun chartCanvasPalette(): ChartCanvasPalette {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    return ChartCanvasPalette(
        lineColor = DdiaryTheme.dataColors.dataGlucose,
        fingerstickColor = DdiaryTheme.dataColors.dataFingerstick,
        insulinColor = DdiaryTheme.dataColors.dataInsulin,
        mealColor = DdiaryTheme.dataColors.dataMeal,
        gridColor = MaterialTheme.colorScheme.outlineVariant,
        surfaceColor = MaterialTheme.colorScheme.surface,
        neutralColor = colors.outOfRangeContent,
        neutralContainerColor = colors.outOfRangeContainer,
    )
}

internal fun chartAccessibilityActions(
    navigation: ChartNavigationCallbacks,
    earlierLabel: String,
    laterLabel: String,
): List<CustomAccessibilityAction> = buildList {
    navigation.onEarlier?.let { callback ->
        add(CustomAccessibilityAction(earlierLabel) { callback(); true })
    }
    navigation.onLater?.let { callback ->
        add(CustomAccessibilityAction(laterLabel) { callback(); true })
    }
}

@Composable
internal fun chartSummary(content: ChartCanvasState): String {
    val values = chartSummaryValues(content.points, content.viewport, content.formatting)
    val counts = chartSummaryEventCounts(content.points, content.events, content.viewport)
    val eventsText = stringResource(
        R.string.chart_summary_events,
        counts.boluses,
        counts.basalDoses,
        counts.meals,
        counts.fingersticks,
    )
    return stringResource(
        R.string.chart_summary,
        stringResource(spanLabelRes(content.span)),
        values.latest,
        values.lowest,
        values.highest,
        values.unit,
        eventsText,
    )
}

@Composable
private fun BoxScope.chartEmptyState(
    empty: ChartEmptyState,
    onOpenSources: (() -> Unit)?,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val textRes = when (empty) {
        ChartEmptyState.NO_DATA_SOURCE -> R.string.chart_empty_no_source
        ChartEmptyState.NO_READINGS_IN_WINDOW -> R.string.chart_empty_window
    }
    Column(
        modifier = Modifier
            .align(Alignment.Center)
            .padding(DdiaryDimensions.space4),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Text(
            text = stringResource(textRes),
            style = typography.body,
            color = colors.glucoseValue,
            textAlign = TextAlign.Center,
        )
        if (empty == ChartEmptyState.NO_DATA_SOURCE && onOpenSources != null) {
            Button(
                onClick = onOpenSources,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.sources_title))
            }
        }
    }
}
