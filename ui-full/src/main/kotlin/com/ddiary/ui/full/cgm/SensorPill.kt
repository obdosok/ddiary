package com.ddiary.ui.full.cgm

/** Status pill and Data sources status line; every value is minutes as of the last emission. */
sealed interface SensorPill {
    data class Streaming(val agoMinutes: Int) : SensorPill

    data class WarmUp(val minutesLeft: Int) : SensorPill

    data class NoPackets(val minutes: Int) : SensorPill

    /** Expired, shut down or failed: the same neutral pill with **New sensor** (UI spec 0010 section 3). */
    data object Ended : SensorPill
}
