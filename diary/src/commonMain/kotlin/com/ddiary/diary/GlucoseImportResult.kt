package com.ddiary.diary

/**
 * Result of one glucose import batch: [written] applied writes, [ignored] stale/equal revisions
 * and user-deleted rows, [skippedInvalid] non-finite or non-positive raw values that a canonical
 * glucose value cannot represent, and [skippedFuture] active events more than 60 seconds ahead of
 * [com.ddiary.common.Clock] now (docs/specs/0003-core-data.md, docs/specs/0001-core-domain.md).
 */
data class GlucoseImportResult(
    val written: Int,
    val ignored: Int,
    val skippedInvalid: Int,
    val skippedFuture: Int = 0,
)
