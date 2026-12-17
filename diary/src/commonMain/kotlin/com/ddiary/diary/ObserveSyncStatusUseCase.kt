package com.ddiary.diary

import com.ddiary.domain.SourceId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Read entry point for the status line: observes one source's sync status, emitting `null` when
 * the source has never synced (docs/specs/0004-diary.md; UI spec 0006).
 */
class ObserveSyncStatusUseCase(private val cursors: SyncCursorRepository) {
    operator fun invoke(source: SourceId): Flow<SyncStatus?> =
        cursors.observeCursor(source).map { cursor ->
            cursor?.let { SyncStatus(it.lastAttemptAtMs, it.lastSuccessAtMs, it.resultCode) }
        }
}
