package com.ddiary.diary

import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port implemented by `:core:data` (ADR 0007; docs/specs/0004-diary.md section 12,
 * docs/specs/0003-core-data.md table 6). [upsertSamples] replaces a re-read minute, keyed by
 * `(source, metric, minute)`. [saveSession], [updateSession] and [deleteSession] are the manual
 * path: [updateSession] changes an active row's editable fields and keeps its provenance, and
 * [deleteSession] soft-deletes it and returns whether an active session was found. [findActiveById]
 * never returns a soft-deleted session. [importBatch] applies samples, sessions and session
 * deletions in one transaction: sessions and deletions match by `(source, externalId)`, and a
 * user-deleted session is never restored by an import. Both observations are ordered by start
 * time then id (samples by minute then metric), include their edges
 * `[fromUtcMs, toUtcMs]` on the start instant, and hide soft-deleted sessions.
 */
interface ActivityRepository {
    suspend fun upsertSamples(samples: List<ActivitySample>)

    suspend fun saveSession(session: ActivitySession, updatedAtMs: Long)

    suspend fun findActiveById(id: String): ActivitySession?

    suspend fun updateSession(session: ActivitySession, updatedAtMs: Long)

    suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean

    suspend fun importBatch(writes: List<ActivityImportWrite>): ActivityImportWriteResult

    fun observeSamples(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySample>>

    fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySession>>
}
