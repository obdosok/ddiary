package com.ddiary.common

/**
 * Fixed redaction-safe log fields — there is no free-text message slot, so a record cannot hold
 * health data, payloads, or secrets by construction (ADR 0008 Decision 4). [error] can only be
 * built from a `Throwable` via [RedactedError.from], which redacts on construction (ADR 0008
 * Decision 5, journal D94); it is null for expected states logged without an attached exception
 * (ADR 0008 Decision 7); [repeatCount] collapses repeats in the adapter (ADR 0008 Decision 8).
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
