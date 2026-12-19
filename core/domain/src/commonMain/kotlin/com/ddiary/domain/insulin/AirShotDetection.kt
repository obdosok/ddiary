package com.ddiary.domain.insulin

/** A dose at or below this size can be a priming shot before a larger one (spec 3.1.3; D200). */
private const val MAX_AIR_SHOT_UNITS = 2.0
private const val MILLIS_PER_MINUTE = 60_000L

/**
 * Pure air-shot rule of docs/specs/0004-diary.md section 3: within one pen's readings ordered by
 * time, a reading of at most 2.0 U is an air shot when the next reading is within [window] and is
 * larger or is itself an air shot (the window is measured per hop); the last reading of a scan is
 * never an air shot. The returned flags follow the order of [readings].
 */
fun detectAirShots(readings: List<PenDoseReading>, window: AirShotWindow): List<Boolean> {
    val windowMs = window.minutes * MILLIS_PER_MINUTE
    val order = readings.indices.sortedWith(
        compareBy<Int> { readings[it].eventTime.utcEpochMs }.thenBy { readings[it].relativeSeconds },
    )
    val flags = BooleanArray(readings.size)
    for (position in order.size - 2 downTo 0) {
        val index = order[position]
        val nextIndex = order[position + 1]
        val reading = readings[index]
        val next = readings[nextIndex]
        flags[index] = reading.units.units <= MAX_AIR_SHOT_UNITS &&
            next.eventTime.utcEpochMs - reading.eventTime.utcEpochMs <= windowMs &&
            (next.units.units > reading.units.units || flags[nextIndex])
    }
    return flags.toList()
}
