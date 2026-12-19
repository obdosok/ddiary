package com.ddiary.dataf

/** Per-minute factory readings; failures throw [LevelFStorageException]. */
interface SensorReadingRepository {
    /**
     * Idempotent, one transaction. A reading replaces a stored one for the same sensor minute only
     * from a higher [ReadingOrigin] priority; `updated_at_ms` comes from the injected clock.
     * Unknown serial: `UNKNOWN_SESSION`.
     */
    suspend fun upsertAll(serial: String, readings: List<SensorReading>)

    /** Readings with `fromUtcMs <= timestamp < toUtcMs` (from inclusive, to exclusive), oldest first. */
    suspend fun readBetween(serial: String, fromUtcMs: Long, toUtcMs: Long): List<SensorReading>

    /** The reading with the newest timestamp, or null. */
    suspend fun latest(serial: String): SensorReading?
}
