package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.GlucoseHistoryReadRepository
import com.ddiary.diary.GlucoseReading
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * SQLDelight adapter for [GlucoseHistoryReadRepository]; runs on the injected I/O dispatcher and
 * keeps the standard visibility contract (docs/specs/0003-core-data.md).
 */
internal class SqlDelightGlucoseHistoryReader(
    database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : GlucoseHistoryReadRepository {
    private val queries = database.glucoseReadingQueries

    override fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        queries.selectVisibleManualFrom(fromUtcEpochMs)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.map(::toReading) }
}
