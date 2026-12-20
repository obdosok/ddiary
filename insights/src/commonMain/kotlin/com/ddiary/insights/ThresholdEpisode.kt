package com.ddiary.insights

import com.ddiary.diary.GlucoseReading

internal const val REARM_MAX_GAP_MS = 10L * MINUTE_MS

/**
 * One low or high episode computed from the whole window: it starts at the first reading outside the
 * bound and ends only after a continuous in-range run (docs/specs/0007-insights.md §6).
 */
internal data class ThresholdEpisode(
    val startMs: Long,
    val outsideRunStartMs: Long,
    val lastOutside: GlucoseReading,
    val outsideNow: Boolean,
)

/**
 * Folds readings sorted by (event time, id) into the episode that is open at the end, or `null`.
 * An in-range run ends an episode at [REARM_MS] of span; a gap above [REARM_MAX_GAP_MS] restarts the run.
 */
internal fun foldEpisode(sorted: List<GlucoseReading>, range: TargetRange, side: RangeStatus): ThresholdEpisode? {
    var start = 0L
    var runStart = 0L
    var lastOutside: GlucoseReading? = null
    var inRangeStart: Long? = null
    var inRangeLast = 0L
    for (reading in sorted) {
        val time = reading.eventTime.utcEpochMs
        if (range.statusOf(reading.value, reading.status) == side) {
            if (lastOutside == null) {
                start = time
                runStart = time
            } else if (inRangeStart != null) {
                runStart = time
            }
            inRangeStart = null
            lastOutside = reading
        } else if (lastOutside != null) {
            val runBegin = inRangeStart?.takeIf { time - inRangeLast <= REARM_MAX_GAP_MS } ?: time
            inRangeStart = runBegin
            inRangeLast = time
            if (time - runBegin >= REARM_MS) {
                lastOutside = null
                inRangeStart = null
            }
        }
    }
    val outside = lastOutside ?: return null
    return ThresholdEpisode(start, runStart, outside, inRangeStart == null)
}
