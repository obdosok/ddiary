package com.ddiary.ui.screen.settings

import com.ddiary.diary.SyncResult

/** Immutable state of the Data sources section and its dialog; only Kotlin/domain values. */
data class DataSourcesUiState(
    val status: LocalCompanionStatus = LocalCompanionStatus.NeverSynced,
    val isSyncing: Boolean = false,
    val showNewSourceDialog: Boolean = false,
    val nowMs: Long = 0L,
)

/** Single place mapping a sync outcome to its user-visible effect (UI spec 0006 section 3). */
internal fun syncResultEffect(result: SyncResult): DataSourcesUiEffect? = when (result) {
    is SyncResult.Synced ->
        if (result.written > 0) DataSourcesUiEffect.Synced(result.written) else DataSourcesUiEffect.UpToDate
    SyncResult.NewSourceInstallation -> null
    SyncResult.Unreachable -> DataSourcesUiEffect.Unreachable
    SyncResult.Failed -> DataSourcesUiEffect.Failed
}
