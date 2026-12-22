package com.ddiary.ingest.healthconnect

/** [hcStageCode] is the SDK's `SleepSessionRecord.STAGE_TYPE_*` constant. */
data class HcSleepStage(val startMs: Long, val endMs: Long, val hcStageCode: Int)
