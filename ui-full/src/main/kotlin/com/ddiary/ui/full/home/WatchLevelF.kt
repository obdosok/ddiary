package com.ddiary.ui.full.home

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import java.util.Locale
import kotlin.math.abs

private const val MINUTE_MS = 60_000L
private const val HORIZON_MS = 60 * MINUTE_MS
private const val HINT_TOLERANCE_MS = 5 * MINUTE_MS
private const val FRESH_READING_MS = 15 * MINUTE_MS
private const val PREDICT_COLOR = "0xBB86FC"
private const val BAND_COLOR = "0x4A3670"
private const val GUIDE_START = "lineLow"

/** Insulin on board as "1.2u"; null for a value that is not a finite number. */
fun watchIob(iobUnits: Double): String? =
    if (iobUnits.isFinite()) String.format(Locale.ENGLISH, "%.1fu", iobUnits) else null

/**
 * The one-hour forecast of the feed (spec 8.2, D251). [points] is null unless the live result is `OK`; the
 * forecast is left out when the newest reading ([latestReadingMs]) is older than 15 minutes. Points in
 * `(now, now + 60 min]` are drawn; the hint needs a point within 5 minutes of now + 60 min. The hint is
 * a number and its band, never a judgement (module spec 0012 rule 2).
 */
fun watchForecast(
    points: List<WatchForecastPoint>?,
    latestReadingMs: Long?,
    nowMs: Long,
    unit: DisplayUnit,
): WatchForecast {
    val fresh = latestReadingMs != null && nowMs - latestReadingMs <= FRESH_READING_MS
    val ahead = points.orEmpty().filter { fresh && it.timeMs > nowMs && it.timeMs <= nowMs + HORIZON_MS }
        .sortedBy { it.timeMs }
    if (ahead.isEmpty()) return WatchForecast.NONE
    fun line(name: String, color: String, pick: (WatchForecastPoint) -> Double) =
        WatchGraphLine(name, color, ahead.map { it.timeMs to shown(pick(it), unit) })
    val target = nowMs + HORIZON_MS
    val nearest = ahead.minBy { abs(it.timeMs - target) }.takeIf { abs(it.timeMs - target) <= HINT_TOLERANCE_MS }
    return WatchForecast(
        lines = listOf(
            line("predict", PREDICT_COLOR) { it.mgDl },
            line("predLo", BAND_COLOR) { it.lowMgDl },
            line("predHi", BAND_COLOR) { it.highMgDl },
        ),
        endMs = ahead.last().timeMs,
        hint = nearest?.let {
            WatchForecastHint(text(it.mgDl, unit), text(it.lowMgDl, unit), text(it.highMgDl, unit))
        },
    )
}

/** Puts [forecast] lines before the target guides, which the watch face draws last. */
fun withForecastLines(lines: List<WatchGraphLine>, forecast: List<WatchGraphLine>): List<WatchGraphLine> {
    if (forecast.isEmpty()) return lines
    val guides = lines.indexOfFirst { it.name == GUIDE_START }.takeIf { it >= 0 } ?: lines.size
    return lines.take(guides) + forecast + lines.drop(guides)
}

private fun shown(mgDl: Double, unit: DisplayUnit) =
    if (unit == DisplayUnit.MG_DL) mgDl else mgDl / GlucoseValue.MG_DL_PER_MMOL_L

private fun text(mgDl: Double, unit: DisplayUnit): String =
    String.format(Locale.ENGLISH, if (unit == DisplayUnit.MG_DL) "%.0f" else "%.1f", shown(mgDl, unit))
