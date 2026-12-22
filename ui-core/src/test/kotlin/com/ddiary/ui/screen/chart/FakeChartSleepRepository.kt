package com.ddiary.ui.screen.chart

import com.ddiary.diary.ObserveSleepWindowUseCase
import com.ddiary.diary.SleepImportWrite
import com.ddiary.diary.SleepImportWriteResult
import com.ddiary.diary.SleepRepository
import com.ddiary.domain.sleep.SleepSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** Sleep port for chart tests: serves sessions by overlap and records the requested ranges. */
internal class FakeChartSleepRepository(
    sessions: List<SleepSession> = emptyList(),
    private val failure: Throwable? = null,
) : SleepRepository {
    val sessions = MutableStateFlow(sessions)
    val requestedRanges = mutableListOf<LongRange>()

    fun useCase(): ObserveSleepWindowUseCase = ObserveSleepWindowUseCase(this)

    override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<SleepSession>> {
        requestedRanges += fromUtcMs..toUtcMs
        if (failure != null) return flow { throw failure }
        return sessions.map { list -> list.filter { it.start.utcEpochMs <= toUtcMs && it.endUtcMs >= fromUtcMs } }
    }

    override suspend fun importBatch(writes: List<SleepImportWrite>): SleepImportWriteResult = error("not used")

    override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean = error("not used")
}
