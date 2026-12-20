package com.ddiary.diary

/** Counts of [ActivityRepository.importBatch]: [written] applied rows, [ignored] stale or user-deleted sessions. */
data class ActivityImportWriteResult(
    val written: Int,
    val ignored: Int,
)
