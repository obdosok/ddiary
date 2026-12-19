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

private val INSULIN_WRITE_FAILED = LogEventCode("diary.insulin_write_failed")

/**
 * Logs insulin storage failures once redacted without health data and maps them to
 * [DomainError.Storage]; cancellation and fatal [Error] are control flow, so they are rethrown
 * unlogged (ADR 0008 Decision 7 amendment).
 */
internal suspend fun <T> persistInsulinWrite(
    traceId: TraceId,
    clock: Clock,
    logger: Logger,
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
                eventCode = INSULIN_WRITE_FAILED,
                error = RedactedError.from(failure),
            ),
        )
        throw DomainError.Storage(failure)
    }
    return result.getOrThrow()
}
