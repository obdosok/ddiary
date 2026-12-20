package com.ddiary.ui.screen.chart

import com.ddiary.diary.ActivityImportWrite
import com.ddiary.diary.ActivityImportWriteResult
import com.ddiary.diary.ActivityRepository
import com.ddiary.diary.ObserveActivityWindowUseCase
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** Activity port for chart tests: serves samples and sessions by range and records the requested ranges. */
internal class FakeChartActivityRepository(
    samples: List<ActivitySample> = emptyList(),
    sessions: List<ActivitySession> = emptyList(),
    private val failure: Throwable? = null,
) : ActivityRepository {
    val samples = MutableStateFlow(samples)
    val sessions = MutableStateFlow(sessions)
    val requestedRanges = mutableListOf<LongRange>()

    fun useCase(): ObserveActivityWindowUseCase = ObserveActivityWindowUseCase(this)

    override fun observeSamples(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySample>> {
        requestedRanges += fromUtcMs..toUtcMs
        if (failure != null) return flow { throw failure }
        return samples.map { list -> list.filter { it.minuteStart.utcEpochMs in fromUtcMs..toUtcMs } }
    }

    override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySession>> =
        sessions.map { list -> list.filter { it.start.utcEpochMs <= toUtcMs && it.endUtcMs >= fromUtcMs } }

    override suspend fun saveSession(session: ActivitySession, updatedAtMs: Long) = error("not used")

    override suspend fun findActiveById(id: String): ActivitySession? = error("not used")

    override suspend fun updateSession(session: ActivitySession, updatedAtMs: Long) = error("not used")

    override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean = error("not used")

    override suspend fun restoreSession(id: String): Boolean = error("not used")

    override suspend fun importBatch(writes: List<ActivityImportWrite>): ActivityImportWriteResult =
        error("not used")
}
