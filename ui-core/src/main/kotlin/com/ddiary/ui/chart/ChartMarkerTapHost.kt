package com.ddiary.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryColors

@Composable
internal fun rememberChartMarkerTargets(
    content: ChartCanvasState,
    geometry: ChartGeometry?,
): List<ChartMarkerTarget> {
    val density = LocalDensity.current
    val laneInsetPx = with(density) { CHART_MARKER_LANE_CENTER_DP.dp.toPx() }
    return remember(geometry, content.events, laneInsetPx) {
        geometry?.let { chartMarkerTargets(content.events, it, laneInsetPx) }.orEmpty()
    }
}

@Composable
internal fun rememberChartMarkerTapHandler(
    content: ChartCanvasState,
    geometry: ChartGeometry?,
    gutters: ChartGutters,
    markerTap: ChartMarkerTapController,
    onOpenRecord: (ChartRecordRef) -> Unit,
): (Offset) -> Unit {
    val density = LocalDensity.current
    val halfExtentPx = with(density) { CHART_MARKER_TOUCH_HALF_DP.dp.toPx() }
    val activityTouchPx = with(density) { CHART_ACTIVITY_TOUCH_DP.dp.toPx() }
    val activityBandHeightPx = with(density) { CHART_ACTIVITY_BAND_HEIGHT_DP.dp.toPx() }
    val sleepTouchPx = with(density) { CHART_SLEEP_TOUCH_DP.dp.toPx() }
    val sleepStripHeightPx = with(density) { CHART_SLEEP_STRIP_HEIGHT_DP.dp.toPx() }
    val targets = rememberChartMarkerTargets(content, geometry)
    val activityBand = rememberChartActivityBand(content)
    val sleepStrip = rememberChartSleepStrip(content)
    val latestOnOpenRecord by rememberUpdatedState(onOpenRecord)
    return { offset ->
        val tapPoint = ChartTapPoint(
            x = offset.x - gutters.left,
            y = offset.y - gutters.top,
            markerHalfExtentPx = halfExtentPx,
            activityTouchPx = activityTouchPx,
            activityBandHeightPx = activityBandHeightPx,
            sleepTouchPx = sleepTouchPx,
            sleepStripHeightPx = sleepStripHeightPx,
        )
        val hits = chartTapHits(
            markerTargets = targets,
            activity = activityBand,
            geometry = geometry,
            point = tapPoint,
            sleep = sleepStrip,
        )
        markerTap.onTap(hits, latestOnOpenRecord, chartActivityPointTap(content.activity, hits, geometry, tapPoint))
    }
}

@Composable
internal fun BoxScope.chartMarkerLayer(
    request: ChartCanvasRequest,
    geometry: ChartGeometry?,
    boxSize: IntSize,
    markerTap: ChartMarkerTapController,
) {
    val content = request.content
    val onOpenRecord = request.onOpenRecord
    val gutters = rememberChartGutters(content)
    chartMarkerAccessibilityNodes(
        targets = rememberChartMarkerTargets(content, geometry) + rememberChartActivityTargets(content, geometry) +
            rememberChartSleepTargets(content, geometry),
        geometry = geometry,
        boxSize = boxSize,
        content = content,
        onOpenRecord = onOpenRecord,
    )
    chartTapReadouts(markerTap, content, geometry, gutters, boxSize)
    chartMarkerMenuHost(markerTap, content, onOpenRecord)
    chartActivityMenuHost(markerTap, content, request.activity)
    chartSleepMenuHost(markerTap, content)
}

@Composable
internal fun chartMarkerMenuHost(
    markerTap: ChartMarkerTapController,
    content: ChartCanvasState,
    onOpenRecord: (ChartRecordRef) -> Unit,
) {
    if (markerTap.menuTargets.isEmpty()) return
    chartMarkerMenu(
        targets = markerTap.menuTargets,
        content = content,
        onSelect = { target -> markerTap.select(target, onOpenRecord) },
        onDismiss = markerTap::dismissMenu,
    )
}

@Composable
internal fun chartMealReadoutOverlay(
    mealEvent: ChartEvent?,
    content: ChartCanvasState,
    geometry: ChartGeometry?,
    gutters: ChartGutters,
    boxSize: IntSize,
) {
    if (mealEvent == null || geometry == null) return
    val mealLine = chartEventReadoutText(mealEvent, content.formatting, chartEventLabels()) ?: return
    val density = LocalDensity.current
    val gapPx = with(density) { READOUT_GAP_DP.dp.toPx() }
    val color = DdiaryColors.from(MaterialTheme.colorScheme).glucoseUnit
    val mealX = geometry.xFor(mealEvent.utcMs)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val x = gutters.left + mealX
        drawLine(
            color = color,
            start = Offset(x, gutters.top),
            end = Offset(x, gutters.top + geometry.size.height),
            strokeWidth = CROSSHAIR_WIDTH_DP.dp.toPx(),
        )
    }
    chartReadoutBubble(
        text = mealLine,
        anchorX = gutters.left + mealX,
        gutters = gutters,
        chartWidthPx = boxSize.width,
        gapPx = gapPx,
    )
}
