package com.ddiary.ui.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
import com.ddiary.ui.format.HistoryDateFormatter
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MILLIS_PER_SECOND = 1_000L
private const val MILLIS_PER_HOUR = 3_600_000L
private const val MILLIS_PER_DAY = 86_400_000L
private const val SIX_HOURS_MS = 6 * MILLIS_PER_HOUR
private const val TWENTY_FOUR_HOURS_MS = 24 * MILLIS_PER_HOUR
private const val SIX_HOUR_TICK_STEP_MS = 6 * MILLIS_PER_HOUR
private const val MIN_Y_MG_DL = 40.0
private const val DEFAULT_MAX_Y_MG_DL = 300.0
private val MAX_Y_MG_DL = MAX_PLAUSIBLE_MG_DL
private const val Y_EXTENSION_STEP_MG_DL = 50.0
private const val MG_DL_TICK_STEP = 50.0
private const val MMOL_TICK_START = 3
private const val MMOL_TICK_STEP = 3

private fun ChartAxes.xFor(utcMs: Long): Float = chartXFor(utcMs, viewport, size.width)

private fun ChartAxes.yFor(mgDl: Double): Float = chartYFor(mgDl, minMgDl, maxMgDl, size.height)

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

    private val visiblePoints: List<ChartPoint> = points.filter {
        it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
            it.utcMs in viewport.startUtcMs..viewport.endUtcMs
    }

    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(formatting.locale)

    private val dateFormatter: HistoryDateFormatter = HistoryDateFormatter(formatting.locale)

    val minMgDl: Double = MIN_Y_MG_DL

    val maxMgDl: Double = computeMaxMgDl(visiblePoints)

    val yTicks: List<YTick> = buildYTicks()

    val xTicks: List<XTick> = buildXTicks()

    val midnightLinesX: List<Float> = localWallTicks(MILLIS_PER_DAY).map { xFor(it) }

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

    private fun buildXTicks(): List<XTick> = when {
        viewport.spanMillis <= SIX_HOURS_MS -> localWallTicks(MILLIS_PER_HOUR).map { timeTick(it) }
        viewport.spanMillis <= TWENTY_FOUR_HOURS_MS -> localWallTicks(SIX_HOUR_TICK_STEP_MS).map { timeTick(it) }
        else -> localWallTicks(MILLIS_PER_DAY).map { dateTick(it) }
    }

    private fun timeTick(utcMs: Long): XTick {
        val offset = ZoneOffset.ofTotalSeconds(offsetSecondsAt(utcMs))
        val localTime = Instant.ofEpochMilli(utcMs).atOffset(offset).toLocalTime()
        return XTick(utcMs, timeFormatter.format(localTime), xFor(utcMs))
    }

    private fun dateTick(utcMs: Long): XTick {
        val offset = ZoneOffset.ofTotalSeconds(offsetSecondsAt(utcMs))
        val localDate = Instant.ofEpochMilli(utcMs).atOffset(offset).toLocalDate()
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

    private fun ceilToMultiple(value: Long, step: Long): Long {
        val floor = value.floorDiv(step) * step
        return if (floor == value) value else floor + step
    }
}
