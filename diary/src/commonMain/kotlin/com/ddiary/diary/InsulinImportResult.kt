package com.ddiary.diary

/**
 * Result of one insulin import batch: [written] applied writes, [ignored] stale/equal revisions
 * and user-deleted rows, and [skipped] invalid or unresolvable active events plus active events
 * more than 60 seconds ahead of [com.ddiary.common.Clock] now (docs/specs/0003-core-data.md,
 * docs/specs/0004-diary.md).
 */
data class InsulinImportResult(
    val written: Int,
    val ignored: Int,
    val skipped: Int,
)
