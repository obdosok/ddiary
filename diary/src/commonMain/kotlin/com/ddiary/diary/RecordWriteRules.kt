package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import kotlin.coroutines.cancellation.CancellationException

/** Logs a record write failure once redacted without values; cancellation and [Error] are rethrown (ADR 0008). */
internal suspend fun <T> persistRecordWrite(
    traceId: TraceId,
    clock: Clock,
    logger: Logger,
    eventCode: LogEventCode,
    action: suspend () -> T,
): T {
    val result = runCatching { action() }
    val failure = result.exceptionOrNull()
    if (failure != null) {
        if (failure is CancellationException || failure is Error) throw failure
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = eventCode,
                error = RedactedError.from(failure),
            ),
        )
        throw DomainError.Storage(failure)
    }
    return result.getOrThrow()
}
