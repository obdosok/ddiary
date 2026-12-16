package com.ddiary.diary

/**
 * Result of one meal import batch: [written] applied writes, [ignored] stale/equal revisions,
 * revision-less repeats, unknown deletions and user-deleted rows, [skippedInvalid] active events
 * carrying invalid grams, a carbs source without carbs, or a manual source with no components,
 * and [skippedFuture] active events more than 60 seconds ahead of [com.ddiary.common.Clock] now
 * (docs/specs/0003-core-data.md, docs/specs/0004-diary.md).
 */
data class MealImportResult(
    val written: Int,
    val ignored: Int,
    val skippedInvalid: Int,
    val skippedFuture: Int = 0,
)
