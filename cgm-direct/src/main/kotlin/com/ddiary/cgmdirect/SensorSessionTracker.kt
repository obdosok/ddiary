package com.ddiary.cgmdirect

/**
 * Tracks the current sensor session across scans: a scan with a new serial ends the previous
 * session and starts a new one, the same serial resumes. Not thread-safe; the caller serialises scans.
 */
class SensorSessionTracker {
    private var current: SensorSerial? = null

    fun onScan(serial: SensorSerial): SessionTransition {
        val previous = current
        current = serial
        return if (previous == serial) {
            SessionTransition.Resumed(serial)
        } else {
            SessionTransition.Started(serial, endedSerial = previous)
        }
    }
}
