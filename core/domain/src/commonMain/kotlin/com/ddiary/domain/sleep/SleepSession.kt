package com.ddiary.domain.sleep

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId

/** One imported sleep session with optional stages (docs/spec.md#35-physical-activity-level-a). */
data class SleepSession(
    val id: String,
    val start: EventTime,
    val endUtcMs: Long,
    val stages: List<SleepStageSpan>,
    val source: SourceId,
    val externalId: String?,
) {
    init {
        require(endUtcMs > start.utcEpochMs) { "Session end must be after its start" }
        require(stagesFit(start.utcEpochMs, endUtcMs, stages)) {
            "Stages must lie inside the session, ordered and not overlapping"
        }
    }

    companion object {
        /** True when every span lies in `[startUtcMs, endUtcMs]` and each begins at or after the previous one's end. */
        fun stagesFit(startUtcMs: Long, endUtcMs: Long, stages: List<SleepStageSpan>): Boolean {
            var cursor = startUtcMs
            for (span in stages) {
                if (span.startUtcMs < cursor || span.endUtcMs > endUtcMs) return false
                cursor = span.endUtcMs
            }
            return true
        }
    }
}
