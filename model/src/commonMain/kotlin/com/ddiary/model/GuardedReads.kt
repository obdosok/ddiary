package com.ddiary.model

import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import kotlin.coroutines.cancellation.CancellationException

private val DIARY_READ_FAILED = LogEventCode("model.diary_read_failed")
private val PROFILE_READ_FAILED = LogEventCode("model.profile_read_failed")

/** The reads of the model services: a failure is logged once, without values, and surfaces typed. */
internal class GuardedReads(private val logger: Logger) {
    suspend fun <T> diary(traceId: TraceId, timeMs: Long, read: suspend () -> T): T =
        guarded(traceId, timeMs, DIARY_READ_FAILED, ModelSnapshotException.Reason.DIARY_READ_FAILED, read)

    suspend fun <T> profile(traceId: TraceId, timeMs: Long, read: suspend () -> T): T =
        guarded(traceId, timeMs, PROFILE_READ_FAILED, ModelSnapshotException.Reason.PROFILE_READ_FAILED, read)

    private suspend fun <T> guarded(
        traceId: TraceId,
        timeMs: Long,
        code: LogEventCode,
        reason: ModelSnapshotException.Reason,
        read: suspend () -> T,
    ): T =
        runCatching { read() }.getOrElse { failure ->
            if (failure is CancellationException || failure is Error) throw failure
            logger.log(
                LogRecord(
                    traceId = traceId,
                    utcEpochMs = timeMs,
                    severity = Severity.ERROR,
                    eventCode = code,
                    error = RedactedError.from(failure),
                ),
            )
            throw ModelSnapshotException(reason)
        }
}
