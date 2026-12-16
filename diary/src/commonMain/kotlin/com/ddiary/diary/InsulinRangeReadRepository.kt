package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Bounded insulin range read mixed into [InsulinRepository]: [observeDosesBetween] keeps the same
 * visibility and ordering as [InsulinRepository.observeDosesFrom] for the half-open window
 * `[fromUtcEpochMs, toUtcEpochMs)` — from inclusive, to exclusive — hiding soft-deleted rows and
 * keeping air shots (docs/specs/0003-core-data.md, docs/specs/0004-diary.md).
 */
interface InsulinRangeReadRepository {
    fun observeDosesBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<InsulinRecord>>
}
