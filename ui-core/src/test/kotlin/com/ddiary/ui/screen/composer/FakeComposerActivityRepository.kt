package com.ddiary.ui.screen.composer

import com.ddiary.diary.ActivityImportWrite
import com.ddiary.diary.ActivityImportWriteResult
import com.ddiary.diary.ActivityRepository
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** In-memory activity port for composer tests; [writeFailure] makes every write throw. */
internal class FakeComposerActivityRepository : ActivityRepository {
    val sessions = linkedMapOf<String, ActivitySession>()
    val deleted = linkedMapOf<String, ActivitySession>()
    var writeFailure: Throwable? = null
    var saveCount = 0
        private set
    var updateCount = 0
        private set

    override suspend fun saveSession(session: ActivitySession, updatedAtMs: Long) {
        writeFailure?.let { throw it }
        saveCount++
        sessions[session.id] = session
    }

    override suspend fun findActiveById(id: String): ActivitySession? = sessions[id]

    override suspend fun updateSession(session: ActivitySession, updatedAtMs: Long) {
        writeFailure?.let { throw it }
        updateCount++
        sessions[session.id] = session
    }

    override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean {
        writeFailure?.let { throw it }
        val session = sessions.remove(id) ?: return false
        deleted[id] = session
        return true
    }

    override suspend fun restoreSession(id: String): Boolean {
        writeFailure?.let { throw it }
        val session = deleted.remove(id) ?: return false
        sessions[id] = session
        return true
    }

    override suspend fun importBatch(writes: List<ActivityImportWrite>): ActivityImportWriteResult =
        error("not used")

    override fun observeSamples(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySample>> = flowOf(emptyList())

    override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySession>> =
        flowOf(sessions.values.toList())
}
