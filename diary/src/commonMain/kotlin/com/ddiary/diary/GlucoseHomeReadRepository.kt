package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Bounded Home glucose reads mixed into [GlucoseRepository]: [observeLatestManualReadings] returns
 * the newest [limit] standard-visible manual readings (`source = 'manual'`) ordered by event time
 * then id descending, and [observeLatestReading] returns the newest standard-visible reading of any
 * source in the same order, or `null` when none (docs/specs/0003-core-data.md,
 * docs/specs/0004-diary.md).
 */
interface GlucoseHomeReadRepository {
    fun observeLatestReading(): Flow<GlucoseReading?>

    fun observeLatestManualReadings(limit: Long): Flow<List<GlucoseReading>>
}
