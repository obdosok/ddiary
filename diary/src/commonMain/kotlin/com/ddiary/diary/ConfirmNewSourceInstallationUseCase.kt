package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.domain.SourceId

/**
 * User's confirmation of a new source installation: clears the stored cursor and pinned id while
 * keeping the attempt/success history, so the next sync starts unpinned and the adapter pins the
 * new installation; already imported records stay (docs/specs/0004-diary.md).
 */
class ConfirmNewSourceInstallationUseCase(
    private val cursors: SyncCursorRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(source: SourceId) {
        val now = clock.nowUtcEpochMs()
        val existing = cursors.find(source) ?: SyncCursor(
            source = source,
            cursorValue = "",
            pinnedSourceId = null,
            lastAttemptAtMs = null,
            lastSuccessAtMs = null,
            resultCode = null,
            updatedAtMs = now,
        )
        cursors.save(
            existing.copy(
                cursorValue = "",
                pinnedSourceId = null,
                updatedAtMs = now,
            ),
        )
    }
}
