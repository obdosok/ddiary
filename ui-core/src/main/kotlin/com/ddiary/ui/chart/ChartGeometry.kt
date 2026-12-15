package com.ddiary.ui.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.HistoryDateFormatter
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs

private const val MILLIS_PER_SECOND = 1_000L
private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_HOUR = 3_600_000L
private const val MILLIS_PER_DAY = 86_400_000L
private const val SIX_HOURS_MS = 6 * MILLIS_PER_HOUR
private const val TWENTY_FOUR_HOURS_MS = 24 * MILLIS_PER_HOUR
private const val SIX_HOUR_TICK_STEP_MS = 6 * MILLIS_PER_HOUR
private const val STRAND_GAP_LIMIT_MS = 15 * MILLIS_PER_MINUTE
private const val STRAND_EDGE_BUFFER_MS = 15 * MILLIS_PER_MINUTE
private const val MIN_Y_MG_DL = 40.0
private const val DEFAULT_MAX_Y_MG_DL = 300.0
private val MAX_Y_MG_DL = MAX_PLAUSIBLE_MG_DL
private const val Y_EXTENSION_STEP_MG_DL = 50.0
private const val MG_DL_TICK_STEP = 50.0
private const val MMOL_TICK_START = 3
private const val MMOL_TICK_STEP = 3

/**
 * Pure chart geometry: time/value to pixels, axis ticks in the display unit, source-channel strands
 * with gaps, `LO`/`HI` edge markers, nearest-point snap, and the dots rule
 * (docs/specs/ui/0006-glucose-chart.md, docs/specs/0006-ui-core.md).
 */
class ChartGeometry(
    val width: Float,
    val height: Float,
    val viewport: ChartViewport,
    val points: List<ChartPoint>,
    val unit: DisplayUnit,
    val formatter: GlucoseFormatter,
    val locale: Locale,
    val offsetSecondsAt: (Long) -> Int,
) {
    data class YTick(val mgDl: Double, val label: String, val y: Float)

    data class XTick(val utcMs: Long, val label: String, val x: Float)

    enum class Edge { BOTTOM, TOP }

    data class EdgeMarker(val point: ChartPoint, val x: Float, val y: Float, val edge: Edge)

    private val visiblePoints: List<ChartPoint> = points.filter {
        it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
            it.utcMs in viewport.startUtcMs..viewport.endUtcMs
    }

    private val strandPoints: List<ChartPoint> = points.filter {
        (it.status == GlucosePlausibilityStatus.OK || it.status == GlucosePlausibilityStatus.OUT_OF_RANGE) &&
            !it.isManual &&
            it.utcMs in (viewport.startUtcMs - STRAND_EDGE_BUFFER_MS)..(viewport.endUtcMs + STRAND_EDGE_BUFFER_MS)
    }

    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)

    private val dateFormatter: HistoryDateFormatter = HistoryDateFormatter(locale)

    val minMgDl: Double = MIN_Y_MG_DL

    val maxMgDl: Double = computeMaxMgDl(visiblePoints)

    val yTicks: List<YTick> = buildYTicks()

    val xTicks: List<XTick> = buildXTicks()

    val midnightLinesX: List<Float> = localWallTicks(MILLIS_PER_DAY).map { xFor(it) }

    val strands: List<List<ChartPoint>> = buildStrands()

    val manualPoints: List<ChartPoint> = visiblePoints.filter { it.isManual }.sortedBy { it.utcMs }

    val edgeMarkers: List<EdgeMarker> = buildEdgeMarkers()

    val showDots: Boolean = viewport.spanMillis <= SIX_HOURS_MS

    fun xFor(utcMs: Long): Float =
        ((utcMs - viewport.startUtcMs).toDouble() / viewport.spanMillis * width).toFloat()

    fun yFor(mgDl: Double): Float {
        val clamped = mgDl.coerceIn(minMgDl, maxMgDl)
        val fraction = ((clamped - minMgDl) / (maxMgDl - minMgDl)).toFloat()
        return height - fraction * height
    }

    fun nearestPoint(utcMs: Long): ChartPoint? = visiblePoints.minWithOrNull(
        compareBy<ChartPoint> { abs(it.utcMs - utcMs) }.thenBy { it.utcMs }.thenBy { it.strand },
    )

    private fun computeMaxMgDl(visible: List<ChartPoint>): Double {
        val highest = visible
            .filter { it.status == GlucosePlausibilityStatus.OK || it.status == GlucosePlausibilityStatus.OUT_OF_RANGE }
            .maxOfOrNull { it.value.mgDl } ?: return DEFAULT_MAX_Y_MG_DL
        var max = DEFAULT_MAX_Y_MG_DL
        while (highest > max && max < MAX_Y_MG_DL) {
            max += Y_EXTENSION_STEP_MG_DL
        }
        return minOf(max, MAX_Y_MG_DL)
    }

    private fun buildYTicks(): List<YTick> = when (unit) {
        DisplayUnit.MG_DL -> buildMgDlTicks()
        DisplayUnit.MMOL_L -> buildMmolTicks()
    }

    private fun buildMgDlTicks(): List<YTick> {
        val ticks = mutableListOf<YTick>()
        var tickMgDl = MG_DL_TICK_STEP
        while (tickMgDl <= maxMgDl) {
            val value = GlucoseValue.fromMgDl(tickMgDl)
            ticks += YTick(value.mgDl, formatter.formatValue(value, unit), yFor(value.mgDl))
            tickMgDl += MG_DL_TICK_STEP
        }
        return ticks
    }

    private fun buildMmolTicks(): List<YTick> {
        val ticks = mutableListOf<YTick>()
        var mmol = MMOL_TICK_START
        var value = GlucoseValue.fromMmolL(mmol.toDouble())
        while (value.mgDl <= maxMgDl) {
            ticks += YTick(value.mgDl, formatter.formatValue(value, unit), yFor(value.mgDl))
            mmol += MMOL_TICK_STEP
            value = GlucoseValue.fromMmolL(mmol.toDouble())
        }
        return ticks
    }

    private fun buildXTicks(): List<XTick> = when {
        viewport.spanMillis <= SIX_HOURS_MS -> localWallTicks(MILLIS_PER_HOUR).map { timeTick(it) }
        viewport.spanMillis <= TWENTY_FOUR_HOURS_MS -> localWallTicks(SIX_HOUR_TICK_STEP_MS).map { timeTick(it) }
        else -> localWallTicks(MILLIS_PER_DAY).map { dateTick(it) }
    }

    private fun timeTick(utcMs: Long): XTick {
        val localTime = Instant.ofEpochMilli(utcMs).atOffset(offsetAt(utcMs)).toLocalTime()
        return XTick(utcMs, timeFormatter.format(localTime), xFor(utcMs))
    }

    private fun dateTick(utcMs: Long): XTick {
        val localDate = Instant.ofEpochMilli(utcMs).atOffset(offsetAt(utcMs)).toLocalDate()
        return XTick(utcMs, dateFormatter.formatDay(localDate.toEpochDay()), xFor(utcMs))
    }

    private fun localWallTicks(stepMs: Long): List<Long> {
        val startOffsetSeconds = offsetSecondsAt(viewport.startUtcMs)
        val localStartMs = viewport.startUtcMs + startOffsetSeconds * MILLIS_PER_SECOND
        var localMs = ceilToMultiple(localStartMs, stepMs)
        val ticks = mutableListOf<Long>()
        while (true) {
            val approximateUtc = localMs - startOffsetSeconds * MILLIS_PER_SECOND
            var utcMs = localMs - offsetSecondsAt(approximateUtc) * MILLIS_PER_SECOND
            val correctedOffset = offsetSecondsAt(utcMs)
            utcMs = localMs - correctedOffset * MILLIS_PER_SECOND
            if (utcMs >= viewport.endUtcMs) break
            if (utcMs >= viewport.startUtcMs && utcMs !in ticks) ticks += utcMs
            localMs += stepMs
        }
        return ticks
    }

    private fun buildStrands(): List<List<ChartPoint>> {
        val segments = mutableListOf<List<ChartPoint>>()
        for ((_, channelPoints) in strandPoints.groupBy { it.strand }) {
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

    private fun buildEdgeMarkers(): List<EdgeMarker> = visiblePoints
        .filter {
            it.status == GlucosePlausibilityStatus.LO || it.status == GlucosePlausibilityStatus.HI
        }
        .sortedBy { it.utcMs }
        .map { point ->
            val isLow = point.status == GlucosePlausibilityStatus.LO
            val edge = if (isLow) Edge.BOTTOM else Edge.TOP
            EdgeMarker(point, xFor(point.utcMs), if (isLow) height else 0f, edge)
        }

    private fun offsetAt(utcMs: Long): ZoneOffset = ZoneOffset.ofTotalSeconds(offsetSecondsAt(utcMs))

    private fun ceilToMultiple(value: Long, step: Long): Long {
        val floor = value.floorDiv(step) * step
        return if (floor == value) value else floor + step
    }
}
