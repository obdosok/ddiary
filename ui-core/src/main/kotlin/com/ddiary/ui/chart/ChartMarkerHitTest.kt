package com.ddiary.ui.chart

import kotlin.math.abs

internal const val CHART_MARKER_TOUCH_TARGET_DP = 48
internal const val CHART_MARKER_TOUCH_HALF_DP = 24
internal const val CHART_MARKER_LANE_CENTER_DP = 9
private const val HALF = 2f

/** Pure lane centre shared by marker drawing and hit targets (UI spec 0006 section 2). */
internal fun chartMarkerLaneCenterY(lane: ChartMarkerLane, height: Float, insetPx: Float): Float {
    val half = height / HALF
    return if (lane == ChartMarkerLane.TOP) {
        insetPx.coerceAtMost(half)
    } else {
        (height - insetPx).coerceAtLeast(half)
    }
}

/**
 * Visible event markers, fingerstick diamonds, and LO/HI edge labels in time/id order. Positions
 * are in plot space; callers add the chart gutters before drawing or hit testing.
 */
internal fun chartMarkerTargets(
    events: List<ChartEvent>,
    geometry: ChartGeometry,
    laneInsetPx: Float,
): List<ChartMarkerTarget> {
    val viewport = geometry.viewport
    val eventTargets = events
        .filter { it.utcMs in viewport.startUtcMs..viewport.endUtcMs }
        .sortedWith(compareBy<ChartEvent> { it.utcMs }.thenBy { it.id })
        .map { event ->
            val lane = chartMarkerLane(event.kind)
            val x = geometry.xFor(event.utcMs)
            ChartMarkerTarget.Event(
                marker = ChartMarker(event = event, x = x, lane = lane, label = null),
                x = x,
                y = chartMarkerLaneCenterY(lane, geometry.size.height, laneInsetPx),
            )
        }
    val fingerstickTargets = geometry.manualPoints.map { point ->
        ChartMarkerTarget.Fingerstick(
            point = point,
            x = geometry.xFor(point.utcMs),
            y = geometry.yFor(point.value.mgDl),
        )
    }
    val edgeTargets = geometry.edgeMarkers.map { ChartMarkerTarget.Edge(it) }
    return eventTargets + fingerstickTargets + edgeTargets
}

/** Markers whose 48 dp square target contains the plot-space point, ordered by time and key. */
internal fun chartMarkerHits(
    targets: List<ChartMarkerTarget>,
    x: Float,
    y: Float,
    halfExtentPx: Float,
): List<ChartMarkerTarget> = targets
    .filter { abs(it.x - x) <= halfExtentPx && abs(it.y - y) <= halfExtentPx }
    .sortedWith(compareBy<ChartMarkerTarget> { it.utcMs }.thenBy { it.key })

internal fun chartMarkerRecordRef(target: ChartMarkerTarget): ChartRecordRef? = when (target) {
    is ChartMarkerTarget.Event -> when (target.marker.event.kind) {
        ChartEventKind.BOLUS, ChartEventKind.BASAL ->
            ChartRecordRef(ChartRecordKind.INSULIN, target.marker.event.id)
        ChartEventKind.MEAL -> null
    }
    is ChartMarkerTarget.Fingerstick ->
        ChartRecordRef(ChartRecordKind.FINGERSTICK, target.point.id)
    is ChartMarkerTarget.Edge, is ChartMarkerTarget.Activity, is ChartMarkerTarget.Sleep -> null
}

internal fun chartMarkerMealEvent(target: ChartMarkerTarget): ChartEvent? =
    (target as? ChartMarkerTarget.Event)
        ?.marker
        ?.event
        ?.takeIf { it.kind == ChartEventKind.MEAL }

internal fun chartMarkerIsActionable(target: ChartMarkerTarget): Boolean =
    chartMarkerRecordRef(target) != null || chartMarkerMealEvent(target) != null ||
        target is ChartMarkerTarget.Activity || target is ChartMarkerTarget.Sleep
