package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.SleepImportWrite
import com.ddiary.diary.SleepImportWriteResult
import com.ddiary.diary.SleepRepository
import com.ddiary.domain.sleep.SleepSession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [SleepRepository] on the injected I/O dispatcher (ADR 0007;
 * docs/specs/0003-core-data.md table 7). [importBatch] is one transaction, so a failing write leaves
 * nothing behind. A re-sent session keeps its id and replaces its stages as a set; a source-deleted one
 * is restored, a user-deleted one never; an import with a revision not above the stored one is ignored.
 * Storage failures propagate to the service.
 */
class SqlDelightSleepRepository(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : SleepRepository {
    private val queries = database.sleepQueries
    private val importWriter = SleepImportWriter(queries)

    override suspend fun importBatch(writes: List<SleepImportWrite>): SleepImportWriteResult =
        withContext(ioDispatcher) {
            database.transactionWithResult {
                val written = writes.count(importWriter::apply)
                SleepImportWriteResult(written = written, ignored = writes.size - written)
            }
        }

    override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean = withContext(ioDispatcher) {
        database.transactionWithResult {
            queries.softDeleteActive(deleted_at_ms = deletedAtMs, id = id).value > 0L
        }
    }

    override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<SleepSession>> =
        queries.selectSessionsWithStagesOverlapping(toUtcMs, fromUtcMs).asFlow().mapToList(ioDispatcher)
            .map { rows -> rows.toSessions() }
}
