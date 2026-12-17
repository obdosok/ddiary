package com.ddiary.diary

/**
 * Persisted form of one source's cursor: the string cursor value and the pinned source
 * installation id (docs/specs/0004-diary.md).
 */
data class StoredSyncCursor(
    val cursorValue: String,
    val pinnedSourceId: String?,
)
