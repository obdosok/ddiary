package com.ddiary.common

/**
 * No free-text message field: a message slot is a leak vector by construction (ADR 0008
 * Decision 4, journal D94).
 */
data class LogRecord(
    val traceId: TraceId,
    val utcEpochMs: Long,
    val severity: Severity,
    val eventCode: LogEventCode,
    val error: RedactedError?,
    val repeatCount: Int = 1,
) {
    init {
        require(repeatCount >= 1) { "Repeat count must be at least 1" }
    }
}
