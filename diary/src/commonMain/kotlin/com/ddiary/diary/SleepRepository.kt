package com.ddiary.diary

import com.ddiary.domain.sleep.SleepSession
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port implemented by `:core:data` (ADR 0007; docs/specs/0004-diary.md section 13,
 * docs/specs/0003-core-data.md table 7). Sleep is import-only. [importBatch] applies sessions and
 * session deletions in one transaction, matched by `(source, externalId)`; a re-imported session
 * replaces its stages as a set. A session deleted by its source (`SessionDeleted`) is restored when
 * the source sends it again; a user-deleted session is never restored by an import. [deleteSession]
 * soft-deletes a session as the user's deletion and returns whether an active session was found.
 * Sessions are ordered by start time then id and read by overlap, so a session is returned when
 * `start <= toUtcMs` and `end >= fromUtcMs` (one starting before the window and running into it, or
 * touching an edge, is included). Soft-deleted sessions are hidden.
 */
interface SleepRepository {
    suspend fun importBatch(writes: List<SleepImportWrite>): SleepImportWriteResult

    suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean

    fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<SleepSession>>
}
