package com.ddiary.ui.screen.settings

/** What the Health Connect row shows (UI spec 0018, "Health Connect row"). */
sealed interface HealthConnectRowState {
    /** Before the first availability and permission check: the row stays hidden. */
    data object Checking : HealthConnectRowState

    data object NotInstalled : HealthConnectRowState

    data object NeedsUpdate : HealthConnectRowState

    /**
     * [refused] is true after the system permission screen came back without all permissions.
     * [canRefresh] is true when only the sleep permission is missing: activity still syncs, so the row keeps Refresh.
     */
    data class AccessNeeded(val refused: Boolean, val canRefresh: Boolean = false) : HealthConnectRowState

    /** [lastSuccessAtMs] is null before the first successful sync. */
    data class Connected(val lastSuccessAtMs: Long?) : HealthConnectRowState

    data class Failed(val lastSuccessAtMs: Long?) : HealthConnectRowState
}
