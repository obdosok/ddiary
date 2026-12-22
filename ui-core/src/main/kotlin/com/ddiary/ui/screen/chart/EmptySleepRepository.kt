package com.ddiary.ui.screen.chart

import com.ddiary.diary.SleepImportWrite
import com.ddiary.diary.SleepImportWriteResult
import com.ddiary.diary.SleepRepository
import com.ddiary.domain.sleep.SleepSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** The chart's default sleep source: no sessions, so the strip stays absent until an app passes a real one (T11.62). */
internal object EmptySleepRepository : SleepRepository {
    override suspend fun importBatch(writes: List<SleepImportWrite>): SleepImportWriteResult =
        error("The chart reads sleep only")

    override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean =
        error("The chart reads sleep only")

    override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<SleepSession>> = flowOf(emptyList())
}
