package com.ddiary.diary

import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port implemented by `:core:data` (ADR 0007; docs/specs/0004-diary.md section 12,
 * docs/specs/0003-core-data.md table 6). Samples are written only through [importBatch], where a
 * re-read minute replaces the stored one, keyed by `(source, metric, minute)`.
 * [saveSession], [updateSession] and [deleteSession] are the manual
 * path: [updateSession] changes an active row's editable fields and keeps its provenance, and
 * [deleteSession] soft-deletes it and returns whether an active session was found. [findActiveById]
 * never returns a soft-deleted session. [importBatch] applies samples, sessions and session
 * deletions in one transaction: sessions and deletions match by `(source, externalId)`. A session
 * deleted by its source (`SessionDeleted`) is restored when the source sends it again; a
 * user-deleted session is never restored by an import. Samples are ordered by minute then metric
 * and read by their minute in `[fromUtcMs, toUtcMs]`, edges included; sessions are ordered by start
 * time then id and read by overlap, so a session is returned when `start <= toUtcMs` and
 * `end >= fromUtcMs` (one starting before the window and running into it, or touching an edge, is
 * included). Soft-deleted sessions are hidden. [restoreSession] clears only the user deletion
 * marker and returns false for an unknown, active or source-deleted session.
 */
interface ActivityRepository {
    suspend fun saveSession(session: ActivitySession, updatedAtMs: Long)

    suspend fun findActiveById(id: String): ActivitySession?

    suspend fun updateSession(session: ActivitySession, updatedAtMs: Long)

    suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean

    suspend fun restoreSession(id: String): Boolean

    suspend fun importBatch(writes: List<ActivityImportWrite>): ActivityImportWriteResult

    fun observeSamples(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySample>>

    fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySession>>
}
