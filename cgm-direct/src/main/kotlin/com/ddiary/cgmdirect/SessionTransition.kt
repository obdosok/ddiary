package com.ddiary.cgmdirect

/** What a scan did to the current sensor session (spec 0008 item 19). */
sealed interface SessionTransition {
    /** A new session started; [endedSerial] is the previous session's sensor, or `null` for the first scan. */
    data class Started(val serial: SensorSerial, val endedSerial: SensorSerial?) : SessionTransition

    /** The scan's serial matches the current session, which continues. */
    data class Resumed(val serial: SensorSerial) : SessionTransition
}
