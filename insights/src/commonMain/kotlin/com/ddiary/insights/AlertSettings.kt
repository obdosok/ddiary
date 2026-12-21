package com.ddiary.insights

private const val LOW_REALERT_MIN = 5
private const val LOW_REALERT_MAX = 60
private const val HIGH_REALERT_MIN = 60
private const val HIGH_REALERT_MAX = 180
private const val HIGH_DELAY_MAX = 60
private const val NO_DATA_MIN = 15
private const val NO_DATA_MAX = 60
private const val RESCUE_PAUSE_MIN = 5
private const val RESCUE_PAUSE_MAX = 45
private const val PERSISTENT_LOW_MIN = 10
private const val PERSISTENT_LOW_MAX = 60

/**
 * Alert settings with the defaults of research 0012 Part A; `null` minutes mean off. Storage and a
 * settings screen come with UI spec 0017 (docs/specs/0007-insights.md §6).
 */
data class AlertSettings(
    val lowEnabled: Boolean = true,
    val highEnabled: Boolean = false,
    val lowRealertMinutes: Int? = 20,
    val highRealertMinutes: Int? = null,
    val highFirstAlertDelayMinutes: Int = 0,
    val noDataMinutes: Int = 20,
    val vibrationOnly: Boolean = false,
    val rescuePauseMinutes: Int? = 20,
    val persistentLowMinutes: Int = 25,
) {
    init {
        require(lowRealertMinutes == null || lowRealertMinutes in LOW_REALERT_MIN..LOW_REALERT_MAX) {
            "lowRealertMinutes must be 5..60 or off"
        }
        require(highRealertMinutes == null || highRealertMinutes in HIGH_REALERT_MIN..HIGH_REALERT_MAX) {
            "highRealertMinutes must be 60..180 or off"
        }
        require(highFirstAlertDelayMinutes in 0..HIGH_DELAY_MAX) {
            "highFirstAlertDelayMinutes must be 0..60"
        }
        require(noDataMinutes in NO_DATA_MIN..NO_DATA_MAX) { "noDataMinutes must be 15..60" }
        require(rescuePauseMinutes == null || rescuePauseMinutes in RESCUE_PAUSE_MIN..RESCUE_PAUSE_MAX) {
            "rescuePauseMinutes must be 5..45 or off"
        }
        require(persistentLowMinutes in PERSISTENT_LOW_MIN..PERSISTENT_LOW_MAX) {
            "persistentLowMinutes must be 10..60"
        }
    }
}
