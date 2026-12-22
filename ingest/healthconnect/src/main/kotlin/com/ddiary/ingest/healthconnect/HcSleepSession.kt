package com.ddiary.ingest.healthconnect

/** A `SleepSessionRecord`; [stages] may be empty (only wrist and ring devices report stages). */
data class HcSleepSession(
    val id: String,
    val startMs: Long,
    val startOffsetSeconds: Int,
    val endMs: Long,
    val stages: List<HcSleepStage>,
)
