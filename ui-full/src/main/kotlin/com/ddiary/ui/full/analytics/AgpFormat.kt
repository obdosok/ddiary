package com.ddiary.ui.full.analytics

import com.ddiary.insights.AgpBin

private const val AGP_BIN_MINUTES = 15
private const val MINUTES_PER_HOUR = 60

/** Top of the AGP y axis: 250 mg/dL or the highest outer value when above it. */
internal fun agpTopMgDl(bins: List<AgpBin?>): Double =
    maxOf(VERY_HIGH_MG_DL, bins.filterNotNull().maxOfOrNull { it.outerHigh } ?: 0.0)

/** Maximal runs of non-empty bins; an empty bin ends a run (no interpolation). */
internal fun agpRuns(bins: List<AgpBin?>): List<IntRange> {
    val runs = mutableListOf<IntRange>()
    var start = -1
    bins.forEachIndexed { index, bin ->
        if (bin != null && start < 0) start = index
        if (bin == null && start >= 0) {
            runs += start until index
            start = -1
        }
    }
    if (start >= 0) runs += start until bins.size
    return runs
}

/** Local time of the start of an AGP bin, "HH:mm". */
internal fun agpBinTime(index: Int): String {
    val minutes = index * AGP_BIN_MINUTES
    return "%02d:%02d".format(minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
}

/** Bin indices of the lowest and the highest median, or `null` when every bin is empty. */
internal fun agpMedianExtremes(bins: List<AgpBin?>): Pair<Int, Int>? {
    val medians = bins.mapIndexedNotNull { index, bin -> bin?.let { index to it.median } }
    if (medians.isEmpty()) return null
    return medians.minBy { it.second }.first to medians.maxBy { it.second }.first
}
