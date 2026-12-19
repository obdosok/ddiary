package com.ddiary.cgmdirect

private const val MILLIS_PER_MINUTE = 60_000L
private const val AGE_SLACK_MINUTES = 5
private const val MAX_AGE_MINUTES = 16 * 24 * 60

/** The sensor-time check of ADR 0011 Section 4, shared by FRAM and BLE replies. */
internal object SensorClock {
    /** The sensor minute at [captureTimeUtcMs], from an [anchor] scan and the whole minutes elapsed, rounded. */
    fun minuteAt(anchor: LastScan, captureTimeUtcMs: Long): Int {
        val sinceAnchor = captureTimeUtcMs - anchor.captureTimeUtcMs
        val elapsed = Math.floorDiv(sinceAnchor + MILLIS_PER_MINUTE / 2, MILLIS_PER_MINUTE)
        return (anchor.ageMinutes + elapsed).coerceIn(-1L, Int.MAX_VALUE.toLong()).toInt()
    }

    /** A sensor clock only moves forward, at the pace of real time (within [AGE_SLACK_MINUTES]). */
    fun consistent(ageMinutes: Int, captureTimeUtcMs: Long, previous: LastScan?): Boolean =
        if (previous == null) {
            ageMinutes in 0..MAX_AGE_MINUTES
        } else {
            val elapsed = ((captureTimeUtcMs - previous.captureTimeUtcMs) / MILLIS_PER_MINUTE).coerceAtLeast(0)
            ageMinutes >= previous.ageMinutes && ageMinutes - previous.ageMinutes <= elapsed + AGE_SLACK_MINUTES
        }
}
