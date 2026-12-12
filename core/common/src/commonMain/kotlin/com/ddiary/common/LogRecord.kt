package com.ddiary.common

/**
 * Fixed redaction-safe log fields — there is no free-text message slot, so a record cannot hold
 * health data, payloads, or secrets by construction (ADR 0008 Decision 4). [stackTrace] must be
 * the pre-redacted output of [redactCauseChain] (ADR 0008 Decision 5). [errorType] and
 * [stackTrace] are null for expected states logged without an attached exception
 * (ADR 0008 Decision 7); [repeatCount] collapses repeats in the adapter (ADR 0008 Decision 8).
 */
data class LogRecord(
    val traceId: TraceId,
    val utcEpochMs: Long,
    val severity: Severity,
    val eventCode: LogEventCode,
    val errorType: String?,
    val stackTrace: String?,
    val repeatCount: Int = 1,
) {
    init {
        require(repeatCount >= 1) { "Repeat count must be at least 1" }
    }
}
