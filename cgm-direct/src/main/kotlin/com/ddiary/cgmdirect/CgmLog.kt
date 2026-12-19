package com.ddiary.cgmdirect

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId

/** Event-code-only logging: no payload slot, so no buffer, MAC, serial or value can leak (spec 0008 Constraints). */
class CgmLog(private val logger: Logger, private val clock: Clock, private val ids: IdGenerator) {
    fun event(code: String, severity: Severity = Severity.WARN, error: Throwable? = null) {
        val redacted = error?.let(RedactedError::from)
        logger.log(LogRecord(TraceId(ids.nextId()), clock.nowUtcEpochMs(), severity, LogEventCode(code), redacted))
    }
}
