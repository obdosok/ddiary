package com.ddiary.data

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.MealPhotoStore
import com.ddiary.diary.PhotoStoreResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * Deletes meal photo files nothing refers to (docs/specs/0003-core-data.md, T03.18). A file is kept when
 * a live meal, a meal soft-deleted within [GRACE_MS], or an `llm_request` row refers to it, or when it is
 * younger than [GRACE_MS] (a photo just taken for a draft that is not saved yet). Composition roots run
 * [run] once on start off the main thread. Without a candidate file the database is not queried. Temp
 * files older than [GRACE_MS] (left by a crash between the temp write and the rename) are deleted too.
 */
class MealPhotoSweep(
    private val database: LevelADatabase,
    private val store: MealPhotoStore,
    private val clock: Clock,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
) {
    /** Returns the number of files deleted; a failing store call is already logged by the store. */
    suspend fun run(traceId: TraceId): Int {
        val now = clock.nowUtcEpochMs()
        val cutoff = now - GRACE_MS
        val staleTemp = withContext(ioDispatcher) {
            (store as? FileMealPhotoStore)?.deleteStaleTempFiles(cutoff, traceId)
        }
        if (staleTemp is PhotoStoreResult.Failure) return 0
        val tempDeleted = (staleTemp as? PhotoStoreResult.Success)?.value ?: 0
        return tempDeleted + deleteOrphans(traceId, now, cutoff)
    }

    private suspend fun deleteOrphans(traceId: TraceId, now: Long, cutoff: Long): Int {
        val listed = (store.listRefs(traceId) as? PhotoStoreResult.Success)?.value
        val candidates = listed?.filter { it.modifiedAtMs <= cutoff }.orEmpty()
        val outcome = if (candidates.isEmpty()) {
            null
        } else {
            withContext(ioDispatcher) {
                runCatching { database.mealQueries.selectReferencedPhotoRefs(cutoff).executeAsList().toSet() }
            }
        }
        val kept = outcome?.let { settle(traceId, now, it) }
        return if (kept == null) {
            0
        } else {
            candidates.count { photo ->
                photo.ref.value !in kept && store.delete(photo.ref, traceId) is PhotoStoreResult.Success
            }
        }
    }

    private fun settle(traceId: TraceId, now: Long, outcome: Result<Set<String>>): Set<String>? {
        return outcome.fold(
            onSuccess = { it },
            onFailure = { error ->
                if (error is CancellationException || error is Error) throw error
                logger.log(
                    LogRecord(
                        traceId = traceId,
                        utcEpochMs = now,
                        severity = Severity.ERROR,
                        eventCode = SWEEP_FAILED,
                        error = RedactedError.from(error),
                    ),
                )
                null
            },
        )
    }

    companion object {
        /** Undo window and draft grace period: 24 hours (docs/specs/0003-core-data.md, T03.18). */
        const val GRACE_MS: Long = 24L * 60L * 60L * 1000L

        private val SWEEP_FAILED = LogEventCode("data.photo_sweep_failed")
    }
}
