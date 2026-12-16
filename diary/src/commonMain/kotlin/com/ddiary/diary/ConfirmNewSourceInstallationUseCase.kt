package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.domain.SourceId

/**
 * User's confirmation of a new source installation: clears the stored cursor, pinned id, and
 * result code while keeping the attempt/success history, so the next sync starts unpinned and the
 * adapter pins the new installation; already imported records stay (docs/specs/0004-diary.md).
 */
class ConfirmNewSourceInstallationUseCase(
    private val cursors: SyncCursorRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(source: SourceId, traceId: TraceId) {
        val now = clock.nowUtcEpochMs()
        val existing = persistSyncStorage(traceId, clock, logger) { cursors.find(source) } ?: SyncCursor(
            source = source,
            cursorValue = "",
            pinnedSourceId = null,
            lastAttemptAtMs = null,
            lastSuccessAtMs = null,
            resultCode = null,
            updatedAtMs = now,
        )
        val confirmed = existing.copy(
            cursorValue = "",
            pinnedSourceId = null,
            resultCode = null,
            updatedAtMs = now,
        )
        persistSyncStorage(traceId, clock, logger) { cursors.save(confirmed) }
    }
}
