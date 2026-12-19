package com.ddiary.platform.background

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import kotlin.coroutines.cancellation.CancellationException

/** Codes and a redacted error only: a job's data never reaches a log line (ADR 0008). */
internal class FailureLogger(
    private val logger: Logger,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    fun error(code: String, throwable: Throwable) {
        logger.log(
            LogRecord(
                traceId = TraceId(ids.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = LogEventCode(code),
                error = RedactedError.from(throwable),
            ),
        )
    }

    /** Logs a failure of [block] once; cancellation and fatal errors keep propagating. */
    inline fun guard(code: String, block: () -> Unit) {
        runCatching(block).onFailure {
            if (it is CancellationException || it is Error) throw it
            error(code, it)
        }
    }

    companion object {
        const val TICK_FAILED = "background.tick_failed"
        const val JOB_FAILED = "background.job_failed"
        const val JOB_START_FAILED = "background.job_start_failed"
        const val CONTENT_FAILED = "background.content_failed"
        const val BOOT_START_FAILED = "background.boot_start_failed"
        const val REVIVE_FAILED = "background.revive_failed"
    }
}
