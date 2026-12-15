package com.ddiary.diary

import com.ddiary.domain.SourceId

/**
 * Persisted sync state of one pull source: the cursor, the pinned source installation id and the
 * last attempt/success timestamps with a result code (docs/specs/0003-core-data.md).
 */
data class SyncCursor(
    val source: SourceId,
    val cursorValue: String,
    val pinnedSourceId: String?,
    val lastAttemptAtMs: Long?,
    val lastSuccessAtMs: Long?,
    val resultCode: String?,
    val updatedAtMs: Long,
)
