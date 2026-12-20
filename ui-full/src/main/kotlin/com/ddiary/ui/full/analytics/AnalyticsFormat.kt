package com.ddiary.ui.full.analytics

import androidx.annotation.StringRes
import com.ddiary.insights.PeriodMetrics
import com.ddiary.insights.TargetRange
import com.ddiary.ui.full.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal const val VERY_HIGH_MG_DL = 250.0
internal const val VERY_LOW_MG_DL = 54.0
internal const val CONSENSUS_LOW_MG_DL = 70
internal const val CONSENSUS_HIGH_MG_DL = 180

private const val PERCENT = 100
private const val SHARE_EPSILON = 1e-9

/** The five consensus bands, top to bottom as drawn (UI spec 0008 section 2). */
internal enum class Band(@StringRes val nameRes: Int) {
    VERY_HIGH(R.string.analytics_band_very_high),
    HIGH(R.string.analytics_band_high),
    IN_RANGE(R.string.analytics_band_in_range),
    LOW(R.string.analytics_band_low),
    VERY_LOW(R.string.analytics_band_very_low),
}

/** Shares by band; high and low exclude their "very" part (UI spec 0008 section 2). */
internal fun PeriodMetrics.bandShares(): Map<Band, Double> = mapOf(
    Band.VERY_HIGH to veryHigh.coerceAtLeast(0.0),
    Band.HIGH to (above - veryHigh).coerceAtLeast(0.0),
    Band.IN_RANGE to inRange.coerceAtLeast(0.0),
    Band.LOW to (below - veryLow).coerceAtLeast(0.0),
    Band.VERY_LOW to veryLow.coerceAtLeast(0.0),
)

internal fun roundedPercent(share: Double): Int = (share * PERCENT).roundToInt()

/** A share above 0 that rounds to 0 is shown as "<1%". */
internal fun isUnderOnePercent(share: Double): Boolean = share > SHARE_EPSILON && roundedPercent(share) == 0

/** The three goals tied to 70–180 mg/dL show only for that range (owner D367). */
internal fun TargetRange.isConsensusRange(): Boolean =
    low.mgDl.roundToInt() == CONSENSUS_LOW_MG_DL && high.mgDl.roundToInt() == CONSENSUS_HIGH_MG_DL

/** Consensus reference text for a row, or `null` when it is hidden for the user's range. */
@StringRes
internal fun goalRes(band: Band, consensusRange: Boolean): Int? = when (band) {
    Band.VERY_HIGH -> R.string.analytics_goal_very_high
    Band.VERY_LOW -> R.string.analytics_goal_very_low
    Band.HIGH -> R.string.analytics_goal_high_together.takeIf { consensusRange }
    Band.IN_RANGE -> R.string.analytics_goal_in_range.takeIf { consensusRange }
    Band.LOW -> R.string.analytics_goal_low_together.takeIf { consensusRange }
}

/**
 * Heights of the stacked bar's segments in the order of [shares]: a segment of 0 is not drawn,
 * any other is at least [minHeight], and the rest share what is left in proportion.
 */
internal fun barSegmentHeights(shares: List<Double>, total: Float, minHeight: Float): List<Float> {
    val present = shares.map { it > SHARE_EPSILON }
    val pinned = shares.indices.map { present[it] && shares[it] * total < minHeight }
    val flexibleShare = shares.indices.filter { present[it] && !pinned[it] }.sumOf { shares[it] }
    val flexibleSpace = (total - minHeight * pinned.count { it }).coerceAtLeast(0f)
    return shares.indices.map { index ->
        when {
            !present[index] -> 0f
            pinned[index] -> minHeight
            else -> (shares[index] / flexibleShare * flexibleSpace).toFloat()
        }
    }
}

/** GMI percent with one decimal in the locale's separator. */
internal fun gmiPercentText(percent: Double, locale: Locale): String = String.format(locale, "%.1f", percent)

/** "d MMM" of the window start and end in [zone]. */
internal fun periodLineDates(
    startUtcMs: Long,
    endUtcMs: Long,
    locale: Locale,
    zone: ZoneId,
): Pair<String, String> {
    val formatter = DateTimeFormatter.ofPattern("d MMM", locale)
    fun text(ms: Long) = formatter.format(Instant.ofEpochMilli(ms).atZone(zone))
    return text(startUtcMs) to text(endUtcMs)
}
