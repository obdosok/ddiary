package com.ddiary.diary

/**
 * Counts returned by [MealRepository.importBatch]: [written] covers inserted, updated and
 * source-deleted rows; [ignored] covers stale/equal revisions, revision-less repeats, unknown
 * deletions, and rows the user deleted (docs/specs/0003-core-data.md).
 */
data class MealImportWriteResult(
    val written: Int,
    val ignored: Int,
)
