package com.ddiary.ui.chart

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlin.math.abs

private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_HOUR = 3_600_000L
private const val SIX_HOURS_MS = 6 * MILLIS_PER_HOUR
private const val STRAND_GAP_LIMIT_MS = 15 * MILLIS_PER_MINUTE
private const val STRAND_EDGE_BUFFER_MS = 15 * MILLIS_PER_MINUTE

internal fun visibleChartPoints(points: List<ChartPoint>, viewport: ChartViewport): List<ChartPoint> =
    points.filter {
        it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
            it.utcMs in viewport.startUtcMs..viewport.endUtcMs
    }

internal fun chartXFor(utcMs: Long, viewport: ChartViewport, width: Float): Float =
    ((utcMs - viewport.startUtcMs).toDouble() / viewport.spanMillis * width).toFloat()

internal fun chartYFor(mgDl: Double, minMgDl: Double, maxMgDl: Double, height: Float): Float {
    val clamped = mgDl.coerceIn(minMgDl, maxMgDl)
    val fraction = ((clamped - minMgDl) / (maxMgDl - minMgDl)).toFloat()
    return height - fraction * height
}

/**
 * Line strands shared by the chart canvas and the minimap: standard line points only (no manual
 * readings, LO/HI or implausible readings), grouped by source-channel strand and split where two
 * consecutive points are more than 15 minutes apart (UI spec 0006; D142).
 */
internal fun chartLineStrands(
    points: List<ChartPoint>,
    fromUtcMs: Long,
    toUtcMs: Long,
): List<List<ChartPoint>> {
    val linePoints = points.filter {
        (it.status == GlucosePlausibilityStatus.OK || it.status == GlucosePlausibilityStatus.OUT_OF_RANGE) &&
            !it.isManual &&
            it.utcMs in fromUtcMs..toUtcMs
    }
    return buildChartLineStrands(linePoints)
}

private fun buildChartLineStrands(linePoints: List<ChartPoint>): List<List<ChartPoint>> {
    val segments = mutableListOf<List<ChartPoint>>()
    for ((_, channelPoints) in linePoints.groupBy { it.strand }) {
        val sorted = channelPoints.sortedBy { it.utcMs }
        val current = mutableListOf<ChartPoint>()
        for (point in sorted) {
            if (current.isNotEmpty() && point.utcMs - current.last().utcMs > STRAND_GAP_LIMIT_MS) {
                segments += current.toList()
                current.clear()
            }
            current += point
        }
        if (current.isNotEmpty()) segments += current.toList()
    }
    return segments.sortedWith(
        compareBy<List<ChartPoint>> { it.first().utcMs }.thenBy { it.first().strand },
    )
}

/**
 * Pure chart geometry: time/value to pixels, source-channel strands with gaps, `LO`/`HI` edge
 * markers, nearest-point snap, and the dots rule; axes come from [ChartAxes]
 * (docs/specs/ui/0006-glucose-chart.md, docs/specs/0006-ui-core.md).
 */
class ChartGeometry(
    val size: ChartSize,
    val viewport: ChartViewport,
    val points: List<ChartPoint>,
    val formatting: ChartFormatting,
    val offsetSecondsAt: (Long) -> Int,
) {
    enum class Edge { BOTTOM, TOP }

    data class EdgeMarker(val point: ChartPoint, val x: Float, val y: Float, val edge: Edge)

    private val visiblePoints: List<ChartPoint> = visibleChartPoints(points, viewport)

    val axes: ChartAxes = ChartAxes(
        size = size,
        viewport = viewport,
        points = points,
        formatting = formatting,
        offsetSecondsAt = offsetSecondsAt,
    )

    val strands: List<List<ChartPoint>> = chartLineStrands(
        points = points,
        fromUtcMs = viewport.startUtcMs - STRAND_EDGE_BUFFER_MS,
        toUtcMs = viewport.endUtcMs + STRAND_EDGE_BUFFER_MS,
    )

    val manualPoints: List<ChartPoint> = visiblePoints.filter { it.isManual }.sortedBy { it.utcMs }

    val edgeMarkers: List<EdgeMarker> = buildEdgeMarkers()

    val showDots: Boolean = viewport.spanMillis <= SIX_HOURS_MS

    fun xFor(utcMs: Long): Float = chartXFor(utcMs, viewport, size.width)

    fun yFor(mgDl: Double): Float = chartYFor(mgDl, axes.minMgDl, axes.maxMgDl, size.height)

    fun nearestPoint(utcMs: Long): ChartPoint? = visiblePoints.minWithOrNull(
        compareBy<ChartPoint> { abs(it.utcMs - utcMs) }.thenBy { it.utcMs }.thenBy { it.strand },
    )

    private fun buildEdgeMarkers(): List<EdgeMarker> = visiblePoints
        .filter {
            it.status == GlucosePlausibilityStatus.LO || it.status == GlucosePlausibilityStatus.HI
        }
        .sortedBy { it.utcMs }
        .map { point ->
            val isLow = point.status == GlucosePlausibilityStatus.LO
            val edge = if (isLow) Edge.BOTTOM else Edge.TOP
            EdgeMarker(point, xFor(point.utcMs), if (isLow) size.height else 0f, edge)
        }
}
