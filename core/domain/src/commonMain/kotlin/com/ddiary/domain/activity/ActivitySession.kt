package com.ddiary.domain.activity

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId

/** One exercise session, imported or manual (docs/spec.md#35-physical-activity-level-a). */
data class ActivitySession(
    val id: String,
    val start: EventTime,
    val endUtcMs: Long,
    val type: ActivityType,
    val intensity: ActivityIntensity?,
    val note: String?,
    val source: SourceId,
    val externalId: String?,
) {
    init {
        require(endUtcMs > start.utcEpochMs) { "Session end must be after its start" }
    }
}
