package com.ddiary.calibration

/**
 * Version 1 of the meter offset method: every number of docs/specs/0010-calibration.md items 3-8.
 * Changing any constant is a new [VERSION] with its own backtest (spec 0010 "Constraints").
 */
object MeterOffsetMethod {
    const val VERSION = 1

    const val PAIRING_WINDOW_MINUTES = 5L
    const val RATE_WINDOW_MINUTES = 15L
    const val RATE_GUARD_MG_DL_PER_MIN = 1.1
    const val DECISION_DELAY_MINUTES = 15L
    const val SANITY_LIMIT_MG_DL = 90.0
    const val OFFSET_MIN_MG_DL = -60.0
    const val OFFSET_MAX_MG_DL = 15.0
    const val FORWARD_HALF_LIFE_HOURS = 12.0
    const val BACKWARD_FADE_HOURS = 2.0
    const val FLOOR_MG_DL = 1.0
}
