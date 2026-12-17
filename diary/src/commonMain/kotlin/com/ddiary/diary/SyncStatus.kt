package com.ddiary.diary

/**
 * Status-line view of one source's persisted sync attempt: last attempt and success times and the
 * result code (docs/specs/0004-diary.md; UI spec 0006).
 */
data class SyncStatus(
    val lastAttemptAtMs: Long?,
    val lastSuccessAtMs: Long?,
    val resultCode: String?,
)
