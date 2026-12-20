package com.ddiary.diary

/** Counts of [SleepRepository.importBatch]: [written] applied rows, [ignored] stale or user-deleted sessions. */
data class SleepImportWriteResult(
    val written: Int,
    val ignored: Int,
)
