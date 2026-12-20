package com.ddiary.ingest.healthconnect

/** An `ExerciseSessionRecord`; [exerciseType] is the SDK's `EXERCISE_TYPE_*` constant. */
data class HcSession(
    val id: String,
    val startMs: Long,
    val startOffsetSeconds: Int,
    val endMs: Long,
    val exerciseType: Int,
    val title: String?,
    val notes: String?,
)
