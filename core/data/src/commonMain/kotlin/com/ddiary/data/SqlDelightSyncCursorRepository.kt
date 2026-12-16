package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.LevelADatabase
import com.ddiary.data.db.Sync_cursor
import com.ddiary.diary.SyncCursor
import com.ddiary.diary.SyncCursorRepository
import com.ddiary.domain.SourceId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [SyncCursorRepository]; the injected I/O dispatcher runs writes and
 * observations, and [save] upserts one complete row per source (docs/specs/0003-core-data.md).
 */
class SqlDelightSyncCursorRepository(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : SyncCursorRepository {
    private val queries = database.syncCursorQueries

    override fun observeCursor(source: SourceId): Flow<SyncCursor?> =
        queries.selectBySource(source.value)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.firstOrNull()?.let(::toCursor) }

    override suspend fun find(source: SourceId): SyncCursor? = withContext(ioDispatcher) {
        queries.selectBySource(source.value).executeAsOneOrNull()?.let(::toCursor)
    }

    override suspend fun save(cursor: SyncCursor): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.insertIfMissing(
                source = cursor.source.value,
                cursor_value = cursor.cursorValue,
                updated_at_ms = cursor.updatedAtMs,
            )
            queries.update(
                cursor_value = cursor.cursorValue,
                pinned_source_id = cursor.pinnedSourceId,
                last_attempt_at_ms = cursor.lastAttemptAtMs,
                last_success_at_ms = cursor.lastSuccessAtMs,
                result_code = cursor.resultCode,
                updated_at_ms = cursor.updatedAtMs,
                source = cursor.source.value,
            )
        }
    }

    private fun toCursor(row: Sync_cursor): SyncCursor = SyncCursor(
        source = SourceId(row.source),
        cursorValue = row.cursor_value,
        pinnedSourceId = row.pinned_source_id,
        lastAttemptAtMs = row.last_attempt_at_ms,
        lastSuccessAtMs = row.last_success_at_ms,
        resultCode = row.result_code,
        updatedAtMs = row.updated_at_ms,
    )
}
