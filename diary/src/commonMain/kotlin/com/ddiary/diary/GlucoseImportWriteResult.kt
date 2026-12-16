package com.ddiary.diary

/**
 * Counts returned by [GlucoseRepository.importBatch]: [written] covers inserted, updated and
 * source-deleted rows; [ignored] covers stale/equal revisions and rows the user deleted
 * (docs/specs/0003-core-data.md).
 */
data class GlucoseImportWriteResult(
    val written: Int,
    val ignored: Int,
)
