package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Manual-only History glucose read mixed into [GlucoseRepository]:
 * [observeManualReadingsFrom] returns standard-visible `source = 'manual'` readings at or after
 * `fromUtcEpochMs`, ordered by event time then id (docs/specs/0003-core-data.md,
 * docs/specs/0004-diary.md).
 */
interface GlucoseHistoryReadRepository {
    fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>>
}
