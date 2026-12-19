package com.ddiary.platform.watch

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId

/** Codes, a status and a redacted error only: no path, query or value reaches a log line (ADR 0008). */
internal class WatchLog(
    private val logger: Logger,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    fun event(severity: Severity, code: String, error: Throwable? = null) {
        logger.log(
            LogRecord(
                traceId = TraceId(ids.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = severity,
                eventCode = LogEventCode(code),
                error = error?.let(RedactedError::from),
            ),
        )
    }

    fun rejected(status: Int) = event(Severity.WARN, "watch.rejected_$status")

    companion object {
        const val BIND_FAILED = "watch.bind_failed"
        const val IPV6_UNAVAILABLE = "watch.ipv6_unavailable"
        const val REQUEST_FAILED = "watch.request_failed"
        const val ACCEPT_FAILED = "watch.accept_failed"
    }
}
