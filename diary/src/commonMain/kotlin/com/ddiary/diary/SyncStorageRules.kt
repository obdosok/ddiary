package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.SourceId
import kotlin.coroutines.cancellation.CancellationException

private val SYNC_STORAGE_FAILED = LogEventCode("diary.sync_storage_failed")

/**
 * Wraps every `SyncCursorRepository` read and write with the shared storage-failure handling and
 * the clock used for cursor timestamps (docs/specs/0004-diary.md; ADR 0008).
 */
class SyncCursorStore(
    private val cursors: SyncCursorRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    fun nowUtcEpochMs(): Long = clock.nowUtcEpochMs()

    suspend fun find(source: SourceId, traceId: TraceId): SyncCursor? =
        persistSyncStorage(traceId, clock, logger) { cursors.find(source) }

    suspend fun save(cursor: SyncCursor, traceId: TraceId) {
        persistSyncStorage(traceId, clock, logger) { cursors.save(cursor) }
    }
}

/**
 * Logs a sync cursor storage failure once redacted without values and surfaces it as
 * [DomainError.Storage]; domain errors, cancellation and fatal [Error] rethrow unchanged (ADR 0008).
 */
internal suspend fun <T> persistSyncStorage(
    traceId: TraceId,
    clock: Clock,
    logger: Logger,
    action: suspend () -> T,
): T {
    val result = runCatching { action() }
    val failure = result.exceptionOrNull()
    if (failure != null) {
        if (failure is DomainError || failure is CancellationException || failure is Error) throw failure
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = SYNC_STORAGE_FAILED,
                error = RedactedError.from(failure),
            ),
        )
        throw DomainError.Storage(failure)
    }
    return result.getOrThrow()
}
