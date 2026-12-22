package com.ddiary.ingest.healthconnect

/**
 * Cursor of the Health Connect sleep source (docs/specs/0005-ingestion-and-platform.md section 3):
 * either a backfill in progress or the one sleep changes token.
 */
sealed interface HealthConnectSleepCursor {
    /** Next UTC day start to read; the backfill ends at [untilMs]. */
    data class Backfill(val nextDayStartMs: Long, val untilMs: Long) : HealthConnectSleepCursor

    data class Tracking(val sleepToken: String) : HealthConnectSleepCursor
}
