package com.ddiary.ui.screen.manualglucose

import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId

/**
 * Logs a redacted Manual Glucose failure with its trace reference; records never contain health data
 * (docs/specs/0006-ui-core.md, ADR 0008).
 */
internal fun logManualGlucoseFailure(
    logger: Logger,
    utcEpochMs: Long,
    eventCode: LogEventCode,
    traceId: TraceId,
    failure: Throwable,
) {
    logger.log(
        LogRecord(
            traceId = traceId,
            utcEpochMs = utcEpochMs,
            severity = Severity.ERROR,
            eventCode = eventCode,
            error = RedactedError.from(failure),
        ),
    )
}
