package com.ddiary.ingest.healthconnect

/**
 * Cursor of the Health Connect activity source (docs/specs/0005-ingestion-and-platform.md section 3):
 * either a backfill in progress or the changes tokens per record type.
 */
sealed interface HealthConnectActivityCursor {
    /** Next UTC day start to read; the backfill ends at [untilMs]. */
    data class Backfill(val nextDayStartMs: Long, val untilMs: Long) : HealthConnectActivityCursor

    data class Tracking(
        val heartRateToken: String,
        val stepsToken: String,
        val sessionToken: String,
    ) : HealthConnectActivityCursor
}
