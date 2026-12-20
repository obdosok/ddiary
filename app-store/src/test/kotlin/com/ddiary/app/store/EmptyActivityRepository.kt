package com.ddiary.app.store

import com.ddiary.diary.ActivityImportWrite
import com.ddiary.diary.ActivityImportWriteResult
import com.ddiary.diary.ActivityRepository
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Activity port without any data, for chart wiring tests that do not show activity. */
internal class EmptyActivityRepository : ActivityRepository {
    override fun observeSamples(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySample>> = flowOf(emptyList())

    override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySession>> = flowOf(emptyList())

    override suspend fun saveSession(session: ActivitySession, updatedAtMs: Long) = error("not used")

    override suspend fun findActiveById(id: String): ActivitySession? = error("not used")

    override suspend fun updateSession(session: ActivitySession, updatedAtMs: Long) = error("not used")

    override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean = error("not used")

    override suspend fun restoreSession(id: String): Boolean = error("not used")

    override suspend fun importBatch(writes: List<ActivityImportWrite>): ActivityImportWriteResult =
        error("not used")
}
