package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Bounded Home insulin reads mixed into [InsulinRepository]: [observeLatestVisibleDoses] returns the
 * newest [limit] active, non-air-shot doses ordered by event time then id descending;
 * [observeVisibleDosesSince] returns active, non-air-shot doses whose instants lie at or after
 * `fromUtcEpochMs`, ordered by event time then id ascending; [observeLatestVisibleBolusDose] returns
 * the newest active, non-air-shot `BOLUS` dose by event time then id descending, or null, so a later
 * basal dose never hides the last bolus on Home (docs/specs/0003-core-data.md,
 * docs/specs/0004-diary.md).
 */
interface InsulinHomeReadRepository {
    fun observeLatestVisibleDoses(limit: Long): Flow<List<InsulinRecord>>

    fun observeVisibleDosesSince(fromUtcEpochMs: Long): Flow<List<InsulinRecord>>

    fun observeLatestVisibleBolusDose(): Flow<InsulinRecord?>
}
