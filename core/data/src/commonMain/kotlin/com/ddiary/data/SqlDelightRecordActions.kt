package com.ddiary.data

import app.cash.sqldelight.db.QueryResult
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.RecordActionsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Shared soft-delete/restore implementation for the glucose, insulin, and meal adapters; each
 * table supplies its own active-only queries, run inside a transaction on the injected I/O
 * dispatcher (docs/specs/0003-core-data.md; T04.19, T04.10).
 */
open class SqlDelightRecordActions internal constructor(
    protected val database: LevelADatabase,
    protected val ioDispatcher: CoroutineDispatcher,
    private val softDeleteQuery: (id: String, deletedAtMs: Long) -> QueryResult<Long>,
    private val restoreQuery: (id: String) -> QueryResult<Long>,
) : RecordActionsRepository {
    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = withContext(ioDispatcher) {
        var changed = false
        database.transaction {
            changed = softDeleteQuery(id, deletedAtMs).value > 0L
        }
        changed
    }

    override suspend fun restore(id: String): Boolean = withContext(ioDispatcher) {
        var changed = false
        database.transaction {
            changed = restoreQuery(id).value > 0L
        }
        changed
    }
}
