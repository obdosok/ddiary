package com.ddiary.domain.activity

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId

private const val MS_PER_MINUTE = 60_000L

/**
 * One minute of an activity [metric]: bpm averaged over the minute or the minute's step count
 * (docs/spec.md#35-physical-activity-level-a). Plausibility bounds belong to the import, not here.
 */
data class ActivitySample(
    val metric: ActivityMetric,
    val minuteStart: EventTime,
    val value: Double,
    val source: SourceId,
    val sourceChannel: String? = null,
) {
    init {
        require(value.isFinite() && value >= 0.0) { "Activity value must be finite and non-negative" }
        require(minuteStart.utcEpochMs % MS_PER_MINUTE == 0L) { "Activity minute must start on a minute boundary" }
    }
}
