package com.ddiary.app.store

/** Fires once per 0 -> 1 started-activity transition (docs/specs/0005-ingestion-and-platform.md). */
internal class ForegroundSyncTrigger(private val onForeground: () -> Unit) {
    private var startedActivities = 0

    fun onActivityStarted() {
        if (startedActivities == 0) {
            startedActivities = 1
            onForeground()
        } else {
            startedActivities++
        }
    }

    fun onActivityStopped() {
        if (startedActivities > 0) startedActivities--
    }
}
