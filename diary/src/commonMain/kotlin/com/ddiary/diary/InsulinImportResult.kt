package com.ddiary.diary

/**
 * Result of one insulin import batch: [written] applied writes, [ignored] stale/equal revisions
 * and user-deleted rows, [skipped] invalid or unresolvable active events plus active events more
 * than 60 seconds ahead of [com.ddiary.common.Clock] now, and [unmatchedProduct] active events
 * written with the default insulin because their product matched no visible catalog entry
 * (docs/specs/0003-core-data.md, docs/specs/0004-diary.md).
 */
data class InsulinImportResult(
    val written: Int,
    val ignored: Int,
    val skipped: Int,
    val unmatchedProduct: Int = 0,
)
