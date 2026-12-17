package com.ddiary.diary

/**
 * Soft delete and restore for one record table behind [GlucoseRepository], [InsulinRepository],
 * and [MealRepository] (docs/specs/0003-core-data.md; T04.19, T04.10). [softDelete] sets
 * `deleted_at_ms` on an active row and returns false when no active row has that id; [restore]
 * clears it on a soft-deleted row and returns false when no soft-deleted row has that id.
 */
interface RecordActionsRepository {
    suspend fun softDelete(id: String, deletedAtMs: Long): Boolean

    suspend fun restore(id: String): Boolean
}
