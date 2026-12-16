package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.GlucoseHomeReadRepository
import com.ddiary.diary.GlucoseReading
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * SQLDelight adapter for [GlucoseHomeReadRepository]; runs on the injected I/O dispatcher and keeps
 * the standard visibility contract (docs/specs/0003-core-data.md).
 */
internal class SqlDelightGlucoseHomeReader(
    database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : GlucoseHomeReadRepository {
    private val queries = database.glucoseReadingQueries

    override fun observeLatestReading(): Flow<GlucoseReading?> =
        queries.selectLatestVisibleReading()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.firstOrNull()?.let(::toReading) }

    override fun observeLatestManualReadings(limit: Long): Flow<List<GlucoseReading>> =
        queries.selectLatestVisibleManualReadings(limit)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.map(::toReading) }
}
