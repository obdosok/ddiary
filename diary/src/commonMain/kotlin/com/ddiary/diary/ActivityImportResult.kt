package com.ddiary.diary

/**
 * Result of one activity import batch: [skippedInvalid] covers non-finite, negative, out-of-bounds
 * or not minute-aligned samples and sessions not ending after their start or longer than 24 hours,
 * [skippedFuture] samples and sessions starting or ending more than 60 seconds ahead of the clock
 * (docs/specs/0004-diary.md section 12).
 */
data class ActivityImportResult(
    val written: Int,
    val ignored: Int,
    val skippedInvalid: Int,
    val skippedFuture: Int,
)
