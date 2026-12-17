package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.SyncResult
import com.ddiary.diary.SyncStatus
import com.ddiary.domain.SourceId
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Collaborators of the Data sources state holder as plain functions (UI spec 0006). */
data class DataSourcesDependencies(
    val syncLocalCompanion: suspend (TraceId) -> SyncResult,
    val observeSyncStatus: (SourceId) -> Flow<SyncStatus?>,
    val confirmNewSourceInstallation: suspend (SourceId, TraceId) -> Unit,
    val idGenerator: IdGenerator,
    val clock: Clock,
    val logger: Logger,
)

/**
 * State holder of the Data sources section and the new-installation dialog: observes the companion
 * sync status, joins a running sync on Refresh, and confirms a new installation only on Import
 * (UI spec 0006 sections 2-4).
 */
class DataSourcesViewModel(
    private val syncLocalCompanion: suspend (TraceId) -> SyncResult,
    private val observeSyncStatus: (SourceId) -> Flow<SyncStatus?>,
    private val confirmNewSourceInstallation: suspend (SourceId, TraceId) -> Unit,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DataSourcesUiState(nowMs = clock.nowUtcEpochMs()))
    private val effectChannel = Channel<DataSourcesUiEffect>(Channel.BUFFERED)
    private var autoDialogShown = false

    val state: StateFlow<DataSourcesUiState> = mutableState.asStateFlow()
    val effects: Flow<DataSourcesUiEffect> = effectChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            observeSyncStatus(SourceId.LOCAL_COMPANION).collect { status ->
                val mapped = mapSyncStatus(status)
                val showDialog = mapped is LocalCompanionStatus.NewInstallation && !autoDialogShown
                if (showDialog) autoDialogShown = true
                mutableState.update { current ->
                    current.copy(
                        status = mapped,
                        nowMs = clock.nowUtcEpochMs(),
                        showNewSourceDialog = current.showNewSourceDialog || showDialog,
                    )
                }
            }
        }
    }

    /** Starts a sync, or joins the one already running without a second visible progress. */
    fun onRefresh() {
        if (state.value.isSyncing) return
        startSync(confirmFirst = false)
    }

    fun onReviewClicked() {
        mutableState.update { it.copy(showNewSourceDialog = true) }
    }

    fun onNotNowClicked() {
        mutableState.update { it.copy(showNewSourceDialog = false) }
    }

    fun onImportClicked() {
        if (!state.value.showNewSourceDialog) return
        mutableState.update { it.copy(showNewSourceDialog = false) }
        if (state.value.isSyncing) return
        startSync(confirmFirst = true)
    }

    private fun startSync(confirmFirst: Boolean) {
        mutableState.update { it.copy(isSyncing = true) }
        viewModelScope.launch {
            val traceId = TraceId(idGenerator.nextId())
            val outcome = runCatching {
                if (confirmFirst) confirmNewSourceInstallation(SourceId.LOCAL_COMPANION, traceId)
                syncLocalCompanion(traceId)
            }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) logRefreshFailure(traceId, failure)
            val result = outcome.getOrDefault(SyncResult.Failed)
            if (result is SyncResult.NewSourceInstallation) autoDialogShown = true
            mutableState.update { current ->
                current.copy(
                    isSyncing = false,
                    nowMs = clock.nowUtcEpochMs(),
                    showNewSourceDialog =
                        current.showNewSourceDialog || result is SyncResult.NewSourceInstallation,
                )
            }
            syncResultEffect(result)?.let { effectChannel.send(it) }
        }
    }

    private fun logRefreshFailure(traceId: TraceId, failure: Throwable) {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = SYNC_REFRESH_FAILED,
                error = RedactedError.from(failure),
            ),
        )
    }
}

private val SYNC_REFRESH_FAILED = LogEventCode("ui.sync_refresh_failed")

private object SyncResultCodes {
    const val SYNCED = "synced"
    const val NEW_INSTALLATION = "new_installation"
    const val UNREACHABLE = "unreachable"
    const val FAILED = "failed"
}

internal fun mapSyncStatus(status: SyncStatus?): LocalCompanionStatus = when {
    status == null -> LocalCompanionStatus.NeverSynced
    status.resultCode == null || status.resultCode == SyncResultCodes.SYNCED ->
        status.lastSuccessAtMs
            ?.let { LocalCompanionStatus.Connected(it) }
            ?: LocalCompanionStatus.NeverSynced
    status.resultCode == SyncResultCodes.NEW_INSTALLATION -> LocalCompanionStatus.NewInstallation
    status.resultCode == SyncResultCodes.UNREACHABLE || status.resultCode == SyncResultCodes.FAILED ->
        status.lastSuccessAtMs
            ?.let { LocalCompanionStatus.NotResponding(it) }
            ?: LocalCompanionStatus.NeverSynced
    else -> status.lastSuccessAtMs
        ?.let { LocalCompanionStatus.NotResponding(it) }
        ?: LocalCompanionStatus.NeverSynced
}
