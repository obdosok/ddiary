package com.ddiary.ingest.healthconnect

/** The Health Connect calls the activity source needs, so tests run without the platform. */
interface HealthConnectReader {
    /** Throws [HealthConnectUnavailableException] or [HealthConnectPermissionException]. */
    suspend fun checkAccess()

    /** All heart-rate records overlapping `[startMs, endMs)`, every page read. */
    suspend fun readHeartRate(startMs: Long, endMs: Long): List<HcHeartRateRecord>

    /** Non-empty 1-minute step buckets of `[startMs, endMs)`. */
    suspend fun readStepMinutes(startMs: Long, endMs: Long): List<HcStepsMinute>

    suspend fun readSessions(startMs: Long, endMs: Long): List<HcSession>

    /** Like [checkAccess] for the sleep read permission only. */
    suspend fun checkSleepAccess()

    /** All sleep sessions overlapping `[startMs, endMs)`, every page read. */
    suspend fun readSleepSessions(startMs: Long, endMs: Long): List<HcSleepSession>

    suspend fun changesToken(type: HcRecordType): String

    suspend fun changes(token: String): HcChanges
}
