package com.ddiary.insights

private const val LOW_REALERT_MIN = 5
private const val LOW_REALERT_MAX = 60
private const val HIGH_REALERT_MIN = 60
private const val HIGH_REALERT_MAX = 180
private const val HIGH_DELAY_MAX = 60
private const val NO_DATA_MIN = 15
private const val NO_DATA_MAX = 60

/**
 * Alert settings with the defaults of research 0012 Part A; `null` minutes mean off. Storage and a
 * settings screen come with UI spec 0017 (docs/specs/0007-insights.md §5).
 */
data class AlertSettings(
    val lowEnabled: Boolean = true,
    val highEnabled: Boolean = false,
    val lowRealertMinutes: Int? = 20,
    val highRealertMinutes: Int? = null,
    val highFirstAlertDelayMinutes: Int = 0,
    val noDataMinutes: Int? = 20,
    val silencedUntilUtcMs: Long? = null,
    val vibrationOnly: Boolean = false,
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
        require(noDataMinutes == null || noDataMinutes in NO_DATA_MIN..NO_DATA_MAX) {
            "noDataMinutes must be 15..60 or off"
        }
    }
}
