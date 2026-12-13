package com.ddiary.platform.logging

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId

internal class CrashLoggingHandler(
    private val logger: FileLogger,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val delegate: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        // The record must reach the file before the previous handler runs, while the finally block
        // always delegates so crash reporting never loses the crash (ADR 0008 Decision 10, T06.10).
        try {
            logger.logCrash(crashRecord(throwable))
        } finally {
            delegate?.uncaughtException(thread, throwable)
        }
    }

    private fun crashRecord(throwable: Throwable): LogRecord = LogRecord(
        traceId = TraceId(idGenerator.nextId()),
        utcEpochMs = clock.nowUtcEpochMs(),
        severity = Severity.ERROR,
        eventCode = LogEventCode(CRASH_EVENT_CODE),
        error = RedactedError.from(throwable),
    )

    private companion object {
        const val CRASH_EVENT_CODE = "app.uncaught_crash"
    }
}
