package com.ddiary.diary

/**
 * Counts returned by [InsulinRepository.importBatch]: [written] covers inserted, updated and
 * source-deleted rows; [ignored] covers stale or equal revisions, revision-less repeats, deletions
 * of unknown rows and writes to user-deleted rows (docs/specs/0003-core-data.md).
 */
data class InsulinImportWriteResult(
    val written: Int,
    val ignored: Int,
)
