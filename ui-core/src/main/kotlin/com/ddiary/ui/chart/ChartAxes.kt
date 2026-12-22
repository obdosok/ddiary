package com.ddiary.ui.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
import com.ddiary.ui.format.HistoryDateFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MILLIS_PER_SECOND = 1_000L
private const val MILLIS_PER_HOUR = 3_600_000L
private const val MILLIS_PER_DAY = 86_400_000L
private const val MILLIS_PER_MINUTE = 60_000L
private const val TWO_HOURS_MS = 2 * MILLIS_PER_HOUR
private const val EIGHT_HOURS_MS = 8 * MILLIS_PER_HOUR
private const val FOURTEEN_HOURS_MS = 14 * MILLIS_PER_HOUR
private const val THIRTY_HOURS_MS = 30 * MILLIS_PER_HOUR
private const val HALF_HOUR_MS = 30 * MILLIS_PER_MINUTE
private const val TWO_HOUR_TICK_STEP_MS = 2 * MILLIS_PER_HOUR
private const val SIX_HOUR_TICK_STEP_MS = 6 * MILLIS_PER_HOUR
private const val MIN_Y_MG_DL = 40.0
private const val DEFAULT_MAX_Y_MG_DL = 250.0
private val MAX_Y_MG_DL = MAX_PLAUSIBLE_MG_DL
private const val Y_EXTENSION_STEP_MG_DL = 50.0
private const val MG_DL_TICK_STEP = 50.0
private const val MMOL_TICK_START = 3
private const val MMOL_TICK_STEP = 3

private fun ChartAxes.xFor(utcMs: Long): Float = chartXFor(utcMs, viewport, size.width)

private fun ChartAxes.yFor(mgDl: Double): Float = chartYFor(mgDl, minMgDl, maxMgDl, size.height)

internal fun chartLocalDateAt(utcMs: Long, offsetSecondsAt: (Long) -> Int): LocalDate {
    val offset = ZoneOffset.ofTotalSeconds(offsetSecondsAt(utcMs))
    return Instant.ofEpochMilli(utcMs).atOffset(offset).toLocalDate()
}

internal fun localWallTicks(
    fromUtcMs: Long,
    toUtcMs: Long,
    stepMs: Long,
    offsetSecondsAt: (Long) -> Int,
): List<Long> {
    val startOffsetSeconds = offsetSecondsAt(fromUtcMs)
    val localStartMs = fromUtcMs + startOffsetSeconds * MILLIS_PER_SECOND
    var localMs = ceilToMultiple(localStartMs, stepMs)
    val ticks = mutableListOf<Long>()
    while (true) {
        val approximateUtc = localMs - startOffsetSeconds * MILLIS_PER_SECOND
        var utcMs = localMs - offsetSecondsAt(approximateUtc) * MILLIS_PER_SECOND
        val correctedOffset = offsetSecondsAt(utcMs)
        utcMs = localMs - correctedOffset * MILLIS_PER_SECOND
        if (utcMs >= toUtcMs) break
        if (utcMs >= fromUtcMs && utcMs !in ticks) ticks += utcMs
        localMs += stepMs
    }
    return ticks
}

private fun ceilToMultiple(value: Long, step: Long): Long {
    val floor = value.floorDiv(step) * step
    return if (floor == value) value else floor + step
}

/**
 * Chart axes: Y bounds and ticks in the display unit, span-specific X ticks, and midnight lines
 * (UI spec 0006; docs/specs/0006-ui-core.md).
 */
class ChartAxes(
    val size: ChartSize,
    val viewport: ChartViewport,
    val points: List<ChartPoint>,
    val formatting: ChartFormatting,
    val offsetSecondsAt: (Long) -> Int,
) {
    data class YTick(val mgDl: Double, val label: String, val y: Float)

    data class XTick(val utcMs: Long, val label: String, val x: Float)

    private val visiblePoints: List<ChartPoint> = visibleChartPoints(points, viewport)

    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(formatting.locale)

    private val dateFormatter: HistoryDateFormatter = HistoryDateFormatter(formatting.locale)

    val minMgDl: Double = MIN_Y_MG_DL

    val maxMgDl: Double = computeMaxMgDl(visiblePoints)

    val yTicks: List<YTick> = buildYTicks()

    val xTicks: List<XTick> = buildXTicks()

    val midnightLinesX: List<Float> =
        localWallTicks(viewport.startUtcMs, viewport.endUtcMs, MILLIS_PER_DAY, offsetSecondsAt).map { xFor(it) }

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

    private fun buildYTicks(): List<YTick> = when (formatting.unit) {
        DisplayUnit.MG_DL -> buildMgDlTicks()
        DisplayUnit.MMOL_L -> buildMmolTicks()
    }

    private fun buildMgDlTicks(): List<YTick> {
        val ticks = mutableListOf<YTick>()
        var tickMgDl = MG_DL_TICK_STEP
        while (tickMgDl <= maxMgDl) {
            val value = GlucoseValue.fromMgDl(tickMgDl)
            ticks += YTick(value.mgDl, formatting.formatter.formatValue(value, formatting.unit), yFor(value.mgDl))
            tickMgDl += MG_DL_TICK_STEP
        }
        return ticks
    }

    private fun buildMmolTicks(): List<YTick> {
        val ticks = mutableListOf<YTick>()
        var mmol = MMOL_TICK_START
        var value = GlucoseValue.fromMmolL(mmol.toDouble())
        while (value.mgDl <= maxMgDl) {
            ticks += YTick(value.mgDl, formatting.formatter.formatValue(value, formatting.unit), yFor(value.mgDl))
            mmol += MMOL_TICK_STEP
            value = GlucoseValue.fromMmolL(mmol.toDouble())
        }
        return ticks
    }

    private fun buildXTicks(): List<XTick> {
        val span = viewport.spanMillis
        val stepMs = when {
            span <= TWO_HOURS_MS -> HALF_HOUR_MS
            span <= EIGHT_HOURS_MS -> MILLIS_PER_HOUR
            span <= FOURTEEN_HOURS_MS -> TWO_HOUR_TICK_STEP_MS
            span <= THIRTY_HOURS_MS -> SIX_HOUR_TICK_STEP_MS
            else -> MILLIS_PER_DAY
        }
        val ticks = localWallTicks(viewport.startUtcMs, viewport.endUtcMs, stepMs, offsetSecondsAt)
        return if (span <= THIRTY_HOURS_MS) {
            ticks.map { timeTick(it) }
        } else {
            ticks.map { dateTick(it) }
        }
    }

    private fun timeTick(utcMs: Long): XTick {
        val offset = ZoneOffset.ofTotalSeconds(offsetSecondsAt(utcMs))
        val localTime = Instant.ofEpochMilli(utcMs).atOffset(offset).toLocalTime()
        return XTick(utcMs, timeFormatter.format(localTime), xFor(utcMs))
    }

    private fun dateTick(utcMs: Long): XTick {
        val localDate = chartLocalDateAt(utcMs, offsetSecondsAt)
        return XTick(utcMs, dateFormatter.formatDay(localDate.toEpochDay()), xFor(utcMs))
    }
}
