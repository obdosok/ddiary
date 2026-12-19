package com.ddiary.ui.full.home

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.RangeStatus
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TimeInRange
import com.ddiary.insights.TrendArrow
import java.util.Locale
import kotlin.math.floor
import kotlin.math.round

private const val PERCENT_TOTAL = 100
private const val NO_TREND = "NONE"
private const val DELTA_DECIMALS_FACTOR = 10.0
private val WATCH_TREND_NAMES = mapOf(
    TrendArrow.FALLING_VERY_FAST to "DoubleDown",
    TrendArrow.FALLING_FAST to "SingleDown",
    TrendArrow.FALLING to "FortyFiveDown",
    TrendArrow.FLAT to "Flat",
    TrendArrow.RISING to "FortyFiveUp",
    TrendArrow.RISING_FAST to "SingleUp",
    TrendArrow.RISING_VERY_FAST to "DoubleUp",
)

/** Level B `bg` fields of the watch feed, ready to serve (spec 8.2); empty strings mean "none". */
data class WatchFields(
    val delta: String = "",
    val trend: String = NO_TREND,
    val isHigh: Boolean = false,
    val isLow: Boolean = false,
    val tir: String = "",
    val tirLow: String = "",
    val tirHigh: String = "",
)

/**
 * Maps the Level B state to the feed fields (spec 8.2, UI spec 0014). [status] is `null` unless the
 * reading is fresh, so delta, trend and flags appear only then; a [sourceTrend] always wins over the
 * app trend and then no app delta is given. Time in range does not depend on freshness.
 */
fun watchFields(
    status: RangeStatus?,
    trend: GlucoseTrend?,
    timeInRange: TimeInRange?,
    unit: DisplayUnit,
    sourceTrend: String? = null,
): WatchFields {
    val percents = (timeInRange as? TimeInRange.Measured)?.let(::tirPercents)
    val tir = WatchFields(
        tir = percents?.inRange?.toString().orEmpty(),
        tirLow = percents?.below?.toString().orEmpty(),
        tirHigh = percents?.above?.toString().orEmpty(),
    )
    if (status == null) return tir
    val flags = tir.copy(isHigh = status == RangeStatus.ABOVE, isLow = status == RangeStatus.BELOW)
    val source = sourceTrend?.takeIf { it.isNotBlank() && it != NO_TREND }
    return when {
        source != null -> flags.copy(trend = source)
        trend != null -> flags.copy(
            delta = watchDelta(trend.delta5MgDl, unit),
            trend = WATCH_TREND_NAMES.getValue(trend.arrow),
        )
        else -> flags
    }
}

/** `"%+.1f"` of the five-minute difference in [unit]; a difference that rounds to zero reads `+0.0`. */
internal fun watchDelta(deltaMgDl: Double, unit: DisplayUnit): String {
    val shown = if (unit == DisplayUnit.MG_DL) deltaMgDl else deltaMgDl / GlucoseValue.MG_DL_PER_MMOL_L
    val rounded = round(shown * DELTA_DECIMALS_FACTOR) / DELTA_DECIMALS_FACTOR
    return String.format(Locale.ENGLISH, "%+.1f", if (rounded == 0.0) 0.0 else rounded)
}

/** Whole percents of the three range classes; they always add up to 100. */
data class TirPercents(val below: Int, val inRange: Int, val above: Int)

/** Largest-remainder rounding of the shares in [measured] to whole percents summing to 100. */
internal fun tirPercents(measured: TimeInRange.Measured): TirPercents {
    val below = measured.belowShare.coerceIn(0.0, 1.0)
    val above = measured.aboveShare.coerceIn(0.0, 1.0 - below)
    val exact = listOf(below, 1.0 - below - above, above).map { it * PERCENT_TOTAL }
    val floors = exact.map { floor(it + FLOOR_EPSILON).toInt() }.toMutableList()
    val order = exact.indices.sortedByDescending { exact[it] - floors[it] }
    repeat(PERCENT_TOTAL - floors.sum()) { floors[order[it]]++ }
    return TirPercents(below = floors[0], inRange = floors[1], above = floors[2])
}

private const val FLOOR_EPSILON = 1e-9

/** One reading for the feed graph; the caller leaves out `IMPLAUSIBLE` ones. */
data class WatchGraphReading(val utcEpochMs: Long, val value: GlucoseValue, val status: GlucosePlausibilityStatus)

/** A named graph line (`color` like `0xFFFF00`) with `[utc ms, value in the display unit]` points. */
data class WatchGraphLine(val name: String, val color: String, val points: List<Pair<Long, Double>>)

/**
 * The 3-hour graph split by the target [range] into `high`, `inRange` and `low` lines, plus the guides
 * `lineLow` and `lineHigh` as one point at [windowStartMs]; these names and colours are what the owner's
 * watch face reads (spec 8.2, D218). Values are in [unit].
 */
fun watchGraphLines(
    readings: List<WatchGraphReading>,
    range: TargetRange,
    unit: DisplayUnit,
    windowStartMs: Long,
): List<WatchGraphLine> {
    fun shown(value: GlucoseValue) = if (unit == DisplayUnit.MG_DL) value.mgDl else value.mmolL
    val byStatus = readings.sortedBy { it.utcEpochMs }
        .groupBy { range.statusOf(it.value, it.status) }
        .mapValues { (_, group) -> group.map { it.utcEpochMs to shown(it.value) } }
    return listOf(
        WatchGraphLine("high", "0xFFFF00", byStatus[RangeStatus.ABOVE].orEmpty()),
        WatchGraphLine("inRange", "0x00FF00", byStatus[RangeStatus.IN_RANGE].orEmpty()),
        WatchGraphLine("low", "0xFF0000", byStatus[RangeStatus.BELOW].orEmpty()),
        WatchGraphLine("lineLow", GUIDE_COLOR, listOf(windowStartMs to shown(range.low))),
        WatchGraphLine("lineHigh", GUIDE_COLOR, listOf(windowStartMs to shown(range.high))),
    )
}

private const val GUIDE_COLOR = "0x424242"
