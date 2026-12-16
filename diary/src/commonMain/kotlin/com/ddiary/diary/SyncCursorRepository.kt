package com.ddiary.diary

import com.ddiary.domain.SourceId
import kotlinx.coroutines.flow.Flow

/**
 * Per-source cursor persistence implemented by `:core:data` (ADR 0007). [observeCursor] and
 * [find] return the stored row or `null` when the source has never synced; [save] upserts the
 * whole row (docs/specs/0003-core-data.md).
 */
interface SyncCursorRepository {
    fun observeCursor(source: SourceId): Flow<SyncCursor?>

    suspend fun find(source: SourceId): SyncCursor?

    suspend fun save(cursor: SyncCursor)
}
