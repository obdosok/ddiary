package com.ddiary.ui.full.home

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.RangeStatus
import com.ddiary.ui.format.GlucoseFormatter
import kotlin.math.abs

/**
 * Level B items of the widget and the notification, ready to draw (UI spec 0015 section 2). [status]
 * is `null` unless the reading is fresh (UI spec 0014), and the colour and range text follow it.
 */
data class LevelBGlance(
    val rangeBandMgDl: Pair<Double, Double>,
    val status: RangeStatus?,
    val rangeText: String?,
    val valueColorArgb: Int?,
    val valueColorNightArgb: Int?,
    val appArrowText: String?,
    val deltaText: String?,
    val spokenSuffix: String?,
)

/**
 * Maps the target range, the latest reading's range status (`null` when not fresh) and the
 * app-computed trend of [state] to display values. In range keeps the neutral ink, so it has no colour.
 */
fun levelBGlance(
    state: LevelBHomeState,
    unit: DisplayUnit,
    formatter: GlucoseFormatter,
    labels: LevelBGlanceLabels,
): LevelBGlance {
    val (range, status, trend) = state
    val rangeText = status?.let { rangeWord(it, labels) }
    val deltaText = trend?.let { formatter.formatDelta(it.delta5MgDl, unit) }
    val trendSpoken = trend?.let {
        spokenTrend(it, deltaText.orEmpty(), formatter.formatDelta(abs(it.delta5MgDl), unit), labels)
    }
    return LevelBGlance(
        rangeBandMgDl = range.low.mgDl to range.high.mgDl,
        status = status,
        rangeText = rangeText,
        valueColorArgb = status?.let { rangeColorArgb(it, dark = false) },
        valueColorNightArgb = status?.let { rangeColorArgb(it, dark = true) },
        appArrowText = trend?.let { arrowGlyph(it.arrow) },
        deltaText = deltaText,
        spokenSuffix = listOfNotNull(rangeText, trendSpoken).joinToString(", ").ifEmpty { null },
    )
}

private fun rangeWord(status: RangeStatus, labels: LevelBGlanceLabels) = when (status) {
    RangeStatus.BELOW -> labels.belowRange
    RangeStatus.ABOVE -> labels.aboveRange
    RangeStatus.IN_RANGE -> labels.inRange
}

private fun rangeColorArgb(status: RangeStatus, dark: Boolean): Int? = when (status) {
    RangeStatus.BELOW -> (if (dark) DARK_RANGE_LOW_ARGB else LIGHT_RANGE_LOW_ARGB).toInt()
    RangeStatus.ABOVE -> (if (dark) DARK_RANGE_HIGH_ARGB else LIGHT_RANGE_HIGH_ARGB).toInt()
    RangeStatus.IN_RANGE -> null
}

private fun spokenTrend(
    trend: GlucoseTrend,
    deltaText: String,
    deltaMagnitudeText: String,
    labels: LevelBGlanceLabels,
): String {
    val magnitude = deltaMagnitudeText.removePrefix("+")
    val signed = when (spokenSign(deltaText, deltaMagnitudeText, trend.delta5MgDl)) {
        SpokenSign.PLUS -> labels.plusTemplate.format(magnitude)
        SpokenSign.MINUS -> labels.minusTemplate.format(magnitude)
        SpokenSign.NONE -> magnitude
    }
    return labels.trendTemplate.format(
        labels.trendWord(trend.arrow),
        labels.deltaTemplate.format(signed),
        labels.appComputed,
    )
}
