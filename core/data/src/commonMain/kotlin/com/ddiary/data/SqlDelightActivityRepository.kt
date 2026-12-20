package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.common.Clock
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.ActivityImportWrite
import com.ddiary.diary.ActivityImportWriteResult
import com.ddiary.diary.ActivityRepository
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [ActivityRepository] on the injected I/O dispatcher (ADR 0007;
 * docs/specs/0003-core-data.md table 6). [importBatch] is one transaction, so a failing write leaves
 * nothing behind. A re-sent session keeps its id; a source-deleted one is restored, a user-deleted one
 * never; an import with a revision not above the stored one is ignored. Sample writes stamp
 * `updated_at_ms` from [clock]. Storage failures propagate to the service.
 */
class SqlDelightActivityRepository(
    private val database: LevelADatabase,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
) : ActivityRepository {
    private val queries = database.activityQueries
    private val importWriter = ActivityImportWriter(queries, clock::nowUtcEpochMs)

    override suspend fun saveSession(session: ActivitySession, updatedAtMs: Long): Unit =
        withContext(ioDispatcher) {
            database.transaction {
                importWriter.insertSession(session, sourceRevision = null, updatedAtMs = updatedAtMs)
            }
        }

    override suspend fun findActiveById(id: String): ActivitySession? = withContext(ioDispatcher) {
        queries.selectActiveById(id).executeAsOneOrNull()?.toSession()
    }

    override suspend fun updateSession(session: ActivitySession, updatedAtMs: Long): Unit =
        withContext(ioDispatcher) {
            database.transaction {
                queries.updateManual(
                    timestamp_utc_ms = session.start.utcEpochMs,
                    utc_offset_sec = session.start.utcOffsetSeconds.toLong(),
                    end_utc_ms = session.endUtcMs,
                    type = session.type.code,
                    intensity = session.intensity?.code,
                    note = session.note,
                    updated_at_ms = updatedAtMs,
                    id = session.id,
                )
            }
        }

    override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean = withContext(ioDispatcher) {
        database.transactionWithResult {
            queries.softDeleteActive(deleted_at_ms = deletedAtMs, id = id).value > 0L
        }
    }

    override suspend fun restoreSession(id: String): Boolean = withContext(ioDispatcher) {
        database.transactionWithResult {
            queries.restoreUserDeleted(updated_at_ms = clock.nowUtcEpochMs(), id = id).value > 0L
        }
    }

    override suspend fun importBatch(writes: List<ActivityImportWrite>): ActivityImportWriteResult =
        withContext(ioDispatcher) {
            database.transactionWithResult {
                val written = writes.count(importWriter::apply)
                ActivityImportWriteResult(written = written, ignored = writes.size - written)
            }
        }

    override fun observeSamples(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySample>> =
        queries.selectSamplesInRange(fromUtcMs, toUtcMs).asFlow().mapToList(ioDispatcher)
            .map { rows -> rows.mapNotNull { it.toSampleOrNull() } }

    override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySession>> =
        queries.selectSessionsOverlapping(toUtcMs, fromUtcMs).asFlow().mapToList(ioDispatcher)
            .map { rows -> rows.map { it.toSession() } }
}
