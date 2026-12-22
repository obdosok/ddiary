package com.ddiary.ui.chart

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/** The meal readout and the band message of the last tap; at most one of them is set. */
@Composable
internal fun chartTapReadouts(
    markerTap: ChartMarkerTapController,
    content: ChartCanvasState,
    geometry: ChartGeometry?,
    gutters: ChartGutters,
    boxSize: IntSize,
) {
    chartMealReadoutOverlay(markerTap.mealEvent, content, geometry, gutters, boxSize)
    chartActivityPointOverlay(markerTap.activityPoint, content, geometry, gutters, boxSize)
}

/** The short message of a tap on the band outside a session, anchored at the tapped time. */
@Composable
internal fun chartActivityPointOverlay(
    point: ChartActivityPoint?,
    content: ChartCanvasState,
    geometry: ChartGeometry?,
    gutters: ChartGutters,
    boxSize: IntSize,
) {
    if (point == null || geometry == null) return
    val gapPx = with(LocalDensity.current) { READOUT_GAP_DP.dp.toPx() }
    chartReadoutBubble(
        text = chartActivityPointText(point, content, chartActivityLabels()),
        anchorX = gutters.left + geometry.xFor(point.utcMs),
        gutters = gutters,
        chartWidthPx = boxSize.width,
        gapPx = gapPx,
    )
}
