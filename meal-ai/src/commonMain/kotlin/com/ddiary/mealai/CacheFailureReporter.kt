package com.ddiary.mealai

import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId

/** Reports a cache failure through the [Logger] port: an event code and the redacted error, never meal text. */
class CacheFailureReporter(
    private val logger: Logger,
    private val idGenerator: IdGenerator,
    private val nowMs: () -> Long,
) {
    fun report(code: LogEventCode, failure: Throwable) {
        logger.log(
            LogRecord(
                traceId = TraceId(idGenerator.nextId()),
                utcEpochMs = nowMs(),
                severity = Severity.WARN,
                eventCode = code,
                error = RedactedError.from(failure),
            ),
        )
    }
}
