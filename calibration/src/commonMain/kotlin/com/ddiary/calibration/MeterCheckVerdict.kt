package com.ddiary.calibration

/**
 * Outcome of evaluating one [MeterCheck] (spec 0010 items 3-5). It mirrors the `:data-f`
 * `CheckVerdict` codes semantically (pending, used, fast_change, no_sensor_data, too_far) but is
 * this module's own type; the name differs so the two never collide.
 */
sealed interface MeterCheckVerdict {
    /** Less than 15 minutes after the check: the rate window is not complete yet. */
    data object Pending : MeterCheckVerdict

    /**
     * No factory minute within ±5 minutes of the check, or fewer than two in the rate window. What is known
     * is carried for the pair log (spec 0010 item 11): [pairedFactoryMgDl] is null without a pair and
     * [rateMgDlPerMin] without a computable rate.
     */
    data class NoSensorData(val pairedFactoryMgDl: Double?, val rateMgDlPerMin: Double?) : MeterCheckVerdict

    /** The factory value changed faster than the rate guard around the check. */
    data class FastChange(val pairedFactoryMgDl: Double, val rateMgDlPerMin: Double) : MeterCheckVerdict

    /** Meter and paired factory value differ by more than the sanity limit. */
    data class TooFar(val pairedFactoryMgDl: Double, val rateMgDlPerMin: Double) : MeterCheckVerdict

    /** Accepted; [offsetMgDl] is clamped and unrounded, [rateMgDlPerMin] the least-squares slope. */
    data class Used(
        val offsetMgDl: Double,
        val pairedFactoryMgDl: Double,
        val rateMgDlPerMin: Double,
    ) : MeterCheckVerdict
}
