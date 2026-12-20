package com.ddiary.insights

import com.ddiary.diary.GlucoseSample
import kotlin.math.ceil
import kotlin.math.floor

/** The outer AGP percentile pair is this and `100 - this` (owner D367; 10/90 is a one-line change). */
internal const val AGP_OUTER_PERCENTILE = 5
internal const val MS_PER_DAY = 86_400_000L
private const val MS_PER_AGP_BIN = 900_000L
private const val MS_PER_SECOND = 1_000L
private const val PERCENT_MAX = 100
private const val MIN_AGP_DAYS = 5
private const val PERCENT = 100.0
private const val QUARTILE_LOW = 25
private const val MEDIAN = 50
private const val QUARTILE_HIGH = 75

internal fun localMs(sample: GlucoseSample): Long = sample.utcEpochMs + sample.utcOffsetSec * MS_PER_SECOND

internal fun localDay(sample: GlucoseSample): Long = localMs(sample).floorDiv(MS_PER_DAY)

/**
 * 24-hour AGP from slots with an own reading only (no carried values); bins are local time of day
 * of the sample (docs/specs/0007-insights.md §5).
 */
internal fun buildAgp(ownSamples: Iterable<GlucoseSample>): AmbulatoryGlucoseProfile {
    val values = List(AGP_BIN_COUNT) { mutableListOf<Double>() }
    val days = List(AGP_BIN_COUNT) { mutableSetOf<Long>() }
    for (sample in ownSamples) {
        val bin = (localMs(sample).mod(MS_PER_DAY) / MS_PER_AGP_BIN).toInt()
        values[bin] += sample.value.mgDl
        days[bin] += localDay(sample)
    }
    return AmbulatoryGlucoseProfile(
        List(AGP_BIN_COUNT) { bin ->
            if (days[bin].size < MIN_AGP_DAYS) null else binOf(values[bin].sorted())
        },
    )
}

private fun binOf(sorted: List<Double>) = AgpBin(
    outerLow = percentile(sorted, AGP_OUTER_PERCENTILE),
    quartileLow = percentile(sorted, QUARTILE_LOW),
    median = percentile(sorted, MEDIAN),
    quartileHigh = percentile(sorted, QUARTILE_HIGH),
    outerHigh = percentile(sorted, PERCENT_MAX - AGP_OUTER_PERCENTILE),
)

/** Linear interpolation between closest ranks of an ascending, non-empty list. */
internal fun percentile(sorted: List<Double>, percent: Int): Double {
    val rank = (sorted.size - 1) * percent / PERCENT
    val lower = floor(rank).toInt()
    val upper = ceil(rank).toInt()
    return sorted[lower] + (rank - lower) * (sorted[upper] - sorted[lower])
}
