package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.SettingsRepository
import com.ddiary.domain.glucose.DisplayUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [SettingsRepository]; the injected I/O dispatcher runs both writes and
 * observations (docs/specs/0003-core-data.md; ADR 0007). The single `user_settings` row is seeded
 * by the schema and migration, so the observation always has a stored display unit.
 */
class SqlDelightSettingsRepository(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : SettingsRepository {
    private val queries = database.userSettingsQueries

    override fun observeDisplayUnit(): Flow<DisplayUnit> =
        queries.selectDisplayUnit().asFlow().mapToList(ioDispatcher).map { rows ->
            DisplayUnit.valueOf(rows.single())
        }

    override suspend fun setDisplayUnit(unit: DisplayUnit): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.updateDisplayUnit(display_unit = unit.name)
        }
    }
}
