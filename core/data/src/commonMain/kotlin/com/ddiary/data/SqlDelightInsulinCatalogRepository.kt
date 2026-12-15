package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.Insulin_catalog
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [InsulinCatalogRepository]; the injected I/O dispatcher runs observations
 * and writes, so composition roots keep SQLite off the main thread (docs/specs/0003-core-data.md;
 * ADR 0007). Catalog order is the query's contract, matching docs/spec.md section 5.2; custom writes
 * never touch built-in rows (`WHERE is_builtin = 0`), and observations keep hidden rows with their
 * flag (D130).
 */
class SqlDelightInsulinCatalogRepository(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : InsulinCatalogRepository {
    private val queries = database.insulinCatalogQueries

    override fun observeEntries(): Flow<List<InsulinCatalogEntry>> =
        queries.selectAll().asFlow().mapToList(ioDispatcher).map { rows -> rows.map(::toEntry) }

    override suspend fun insertCustom(entry: InsulinCatalogEntry): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.insertCustom(
                id = entry.id,
                name = entry.name,
                category = entry.category.name,
                onset = entry.onset,
                peak = entry.peak,
                total_duration = entry.totalDuration,
            )
        }
    }

    override suspend fun updateCustom(entry: InsulinCatalogEntry, changeCategory: Boolean): Unit =
        withContext(ioDispatcher) {
            database.transaction {
                if (changeCategory) {
                    queries.updateCustomChangeCategory(
                        id = entry.id,
                        name = entry.name,
                        category = entry.category.name,
                        onset = entry.onset,
                        peak = entry.peak,
                        total_duration = entry.totalDuration,
                    )
                } else {
                    queries.updateCustomKeepCategory(
                        id = entry.id,
                        name = entry.name,
                        onset = entry.onset,
                        peak = entry.peak,
                        total_duration = entry.totalDuration,
                    )
                }
            }
        }

    override suspend fun setHidden(id: String, hidden: Boolean): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.setHidden(id = id, is_hidden = if (hidden) 1L else 0L)
        }
    }

    private fun toEntry(row: Insulin_catalog): InsulinCatalogEntry = InsulinCatalogEntry(
        id = row.id,
        name = row.name,
        category = InsulinCategory.valueOf(row.category),
        onset = row.onset,
        peak = row.peak,
        totalDuration = row.total_duration,
        isBuiltIn = row.is_builtin != 0L,
        isHidden = row.is_hidden != 0L,
    )
}
