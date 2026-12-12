package com.ddiary.domain

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3_600
private const val SECONDS_PER_DAY = 86_400L
private const val MAX_OFFSET_SECONDS = 18 * SECONDS_PER_HOUR

/** Instant plus the local offset recorded with it (see docs/specs/0001-core-domain.md). */
data class EventTime(val utcEpochMs: Long, val utcOffsetSeconds: Int) {
    init {
        require(utcOffsetSeconds in -MAX_OFFSET_SECONDS..MAX_OFFSET_SECONDS) {
            "UTC offset must be within 18 hours"
        }
    }

    // Whole seconds are floored before adding the offset, so extreme epoch values cannot overflow.
    private val localEpochSecond: Long
        get() = utcEpochMs.floorDiv(MILLIS_PER_SECOND) + utcOffsetSeconds

    val localEpochDay: Long
        get() = localEpochSecond.floorDiv(SECONDS_PER_DAY)

    val localSecondOfDay: Int
        get() = localEpochSecond.mod(SECONDS_PER_DAY).toInt()

    val hour: Int
        get() = localSecondOfDay / SECONDS_PER_HOUR

    val minute: Int
        get() = localSecondOfDay % SECONDS_PER_HOUR / SECONDS_PER_MINUTE

    val second: Int
        get() = localSecondOfDay % SECONDS_PER_MINUTE
}
