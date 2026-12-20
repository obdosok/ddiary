package com.ddiary.domain.sleep

/** One stage of a sleep session over `[startUtcMs, endUtcMs)` (docs/spec.md#35-physical-activity-level-a). */
data class SleepStageSpan(
    val stage: SleepStage,
    val startUtcMs: Long,
    val endUtcMs: Long,
) {
    init {
        require(endUtcMs > startUtcMs) { "Stage end must be after its start" }
    }
}
