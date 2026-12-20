package com.ddiary.diary

/**
 * Result of one sleep import batch: [skippedInvalid] covers sessions not ending after their start,
 * longer than 24 hours or with stages outside the session, unordered or overlapping,
 * [skippedFuture] sessions starting or ending more than 60 seconds ahead of the clock
 * (docs/specs/0004-diary.md section 13).
 */
data class SleepImportResult(
    val written: Int,
    val ignored: Int,
    val skippedInvalid: Int,
    val skippedFuture: Int,
)
