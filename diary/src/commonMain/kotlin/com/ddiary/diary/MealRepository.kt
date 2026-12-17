package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Persistence port implemented by `:core:data` (ADR 0007; docs/specs/0003-core-data.md).
 * [importBatch] applies a whole batch of source meals/deletions in one transaction:
 * `(source, external_id)` dedup with higher `source_revision` wins, source deletions soft-delete
 * with the source marker, and a user-deleted meal is never changed by any import (D135).
 * [observeMealsBetween] returns active meals in the half-open window
 * `[fromUtcEpochMs, toUtcEpochMs)` — from inclusive, to exclusive — hiding soft-deleted rows and
 * ordered by event time then id for the chart and History. [observeHasMealsBefore] reports whether an
 * active meal is strictly older than [utcEpochMs], and [observeLatestMeals] returns the newest [limit]
 * active meals ordered by event time then id descending for Home's latest records
 * (docs/specs/0003-core-data.md, docs/specs/0004-diary.md).
 */
interface MealRepository {
    suspend fun importBatch(writes: List<MealImportWrite>): MealImportWriteResult

    fun observeMealsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<MealReading>>

    fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean>

    fun observeLatestMeals(limit: Long): Flow<List<MealReading>>
}
