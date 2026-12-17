package com.ddiary.ui.screen.settings

/** Local companion status line of the Data sources section (UI spec 0006 section 2). */
sealed interface LocalCompanionStatus {
    data object NeverSynced : LocalCompanionStatus

    data object NewInstallation : LocalCompanionStatus

    data class Connected(val lastSuccessAtMs: Long) : LocalCompanionStatus

    data class NotResponding(val lastSuccessAtMs: Long) : LocalCompanionStatus
}
