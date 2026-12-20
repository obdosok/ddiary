package com.ddiary.diary

/**
 * Result of one activity import batch: [skippedInvalid] covers non-finite, negative or out-of-bounds
 * values and sessions not ending after their start, [skippedFuture] samples more than 60 seconds
 * ahead of the clock (docs/specs/0004-diary.md section 12).
 */
data class ActivityImportResult(
    val written: Int,
    val ignored: Int,
    val skippedInvalid: Int,
    val skippedFuture: Int,
)
