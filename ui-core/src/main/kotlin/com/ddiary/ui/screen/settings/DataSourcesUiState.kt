package com.ddiary.ui.screen.settings

import com.ddiary.diary.SyncResult

/** Local companion status line of the Data sources section (UI spec 0006 section 2). */
sealed interface LocalCompanionStatus {
    data object NeverSynced : LocalCompanionStatus

    data object NewInstallation : LocalCompanionStatus

    data class Connected(val lastSuccessAtMs: Long) : LocalCompanionStatus

    data class NotResponding(val lastSuccessAtMs: Long) : LocalCompanionStatus
}

/** Immutable state of the Data sources section and its dialog; only Kotlin/domain values. */
data class DataSourcesUiState(
    val status: LocalCompanionStatus = LocalCompanionStatus.NeverSynced,
    val isSyncing: Boolean = false,
    val showNewSourceDialog: Boolean = false,
    val nowMs: Long = 0L,
)

/** One-shot result of a user-initiated sync, shown as a snackbar (UI spec 0006 section 3). */
sealed interface DataSourcesUiEffect {
    data class Synced(val written: Int) : DataSourcesUiEffect

    data object UpToDate : DataSourcesUiEffect

    data object Unreachable : DataSourcesUiEffect

    data object Failed : DataSourcesUiEffect
}

/** Single place mapping a sync outcome to its user-visible effect (UI spec 0006 section 3). */
internal fun syncResultEffect(result: SyncResult): DataSourcesUiEffect? = when (result) {
    is SyncResult.Synced ->
        if (result.written > 0) DataSourcesUiEffect.Synced(result.written) else DataSourcesUiEffect.UpToDate
    SyncResult.NewSourceInstallation -> null
    SyncResult.Unreachable -> DataSourcesUiEffect.Unreachable
    SyncResult.Failed -> DataSourcesUiEffect.Failed
}
