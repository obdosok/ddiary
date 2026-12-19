package com.ddiary.cgmdirect

private const val MILLIS_PER_MINUTE = 60_000L
private const val AGE_SLACK_MINUTES = 5
private const val MAX_AGE_MINUTES = 16 * 24 * 60

/** The sensor-time check of ADR 0011 Section 4, shared by FRAM and BLE replies. */
internal object SensorClock {
    /** A sensor clock only moves forward, at the pace of real time (within [AGE_SLACK_MINUTES]). */
    fun consistent(ageMinutes: Int, captureTimeUtcMs: Long, previous: LastScan?): Boolean =
        if (previous == null) {
            ageMinutes in 0..MAX_AGE_MINUTES
        } else {
            val elapsed = ((captureTimeUtcMs - previous.captureTimeUtcMs) / MILLIS_PER_MINUTE).coerceAtLeast(0)
            ageMinutes >= previous.ageMinutes && ageMinutes - previous.ageMinutes <= elapsed + AGE_SLACK_MINUTES
        }
}
