package com.ddiary.platform.logging

import com.ddiary.common.Severity

/**
 * A record read back from the kept log files. It is a read-only view of plain strings, not a
 * `RedactedError`: the trace was redacted when it was written, and nothing read here can re-enter the
 * logger (ADR 0008 Decision 5, journal D94).
 */
data class LoggedRecord(
    val traceId: String,
    val utcEpochMs: Long,
    val severity: Severity,
    val eventCode: String,
    val repeatCount: Int,
    val errorType: String?,
    val stackTrace: String?,
)
