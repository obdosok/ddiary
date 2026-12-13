package com.ddiary.platform.logging

/**
 * Defaults follow ADR 0008 Decision 11 and the owner-approved T06.10 defaults (journal D105).
 * `maxTraceChars` caps the escaped stack-trace field in UTF-16 chars; the truncation marker is
 * appended after the cap (T06.10).
 */
data class FileLoggerConfig(
    val aggregationWindowMs: Long = DEFAULT_AGGREGATION_WINDOW_MS,
    val flushIntervalMs: Long = DEFAULT_FLUSH_INTERVAL_MS,
    val maxFileBytes: Long = DEFAULT_MAX_FILE_BYTES,
    val maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
    val retentionDays: Int = DEFAULT_RETENTION_DAYS,
    val maxTraceChars: Int = DEFAULT_MAX_TRACE_CHARS,
) {
    init {
        require(aggregationWindowMs > 0 && flushIntervalMs > 0) {
            "Aggregation window and flush interval must be positive"
        }
        require(maxFileBytes > 0 && maxTotalBytes >= maxFileBytes) {
            "The per-file cap must be positive and the total cap must cover at least one file"
        }
        require(retentionDays > 0) { "Retention must be at least one day" }
        require(maxTraceChars > 0) { "Trace cap must be positive" }
        require(maxTraceChars.toLong() < maxFileBytes) {
            "The trace cap must be smaller than the per-file cap (coarse guard)"
        }
    }

    companion object {
        const val DEFAULT_AGGREGATION_WINDOW_MS: Long = 60_000L
        const val DEFAULT_FLUSH_INTERVAL_MS: Long = 1_000L
        const val DEFAULT_MAX_FILE_BYTES: Long = 1_048_576L
        const val DEFAULT_MAX_TOTAL_BYTES: Long = 5_242_880L
        const val DEFAULT_RETENTION_DAYS: Int = 14
        const val DEFAULT_MAX_TRACE_CHARS: Int = 65_536
    }
}
