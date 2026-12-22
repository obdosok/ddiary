package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.SyncResult
import com.ddiary.diary.SyncStatus
import com.ddiary.domain.SourceId
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of the Health Connect row in Settings → Data sources: maps availability, permissions
 * and the last sync to one row state, re-checks them when the screen resumes, and runs Refresh
 * without starting a second sync while one runs (UI spec 0018).
 */
class HealthConnectSourceViewModel(private val dependencies: HealthConnectSourceDependencies) : ViewModel() {
    private val mutableState = MutableStateFlow(HealthConnectSourceUiState(nowMs = dependencies.clock.nowUtcEpochMs()))
    private var availability: HealthConnectAvailability? = null
    private var hasPermissions = false
    private var hasSleepPermission = false
    private var refused = false
    private var status: SyncStatus? = null
    private var refreshFailed: Boolean? = null

    val state: StateFlow<HealthConnectSourceUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            dependencies.observeSyncStatus(SourceId.HEALTH_CONNECT).collect { next ->
                status = next
                refreshFailed = null
                publish()
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(MINUTE_MS)
                publish()
            }
        }
        onResumed()
    }

    /** Re-reads the install state and the permissions: the user may have changed them outside the app. */
    fun onResumed() {
        viewModelScope.launch { recheckAccess() }
    }

    /** The system permission screen came back: a missing permission now means a refusal. */
    fun onPermissionResult() {
        viewModelScope.launch {
            recheckAccess()
            if (availability == HealthConnectAvailability.Installed && !(hasPermissions && hasSleepPermission)) {
                refused = true
                publish()
            }
        }
    }

    fun onRefresh() {
        if (mutableState.value.isSyncing || !canRefresh()) return
        mutableState.update { it.copy(isSyncing = true) }
        viewModelScope.launch {
            val traceId = TraceId(dependencies.idGenerator.nextId())
            val outcome = runCatching { dependencies.syncHealthConnect(traceId) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) logRefreshFailure(traceId, failure)
            refreshFailed = outcome.getOrDefault(SyncResult.Failed) !is SyncResult.Synced
            mutableState.update { it.copy(isSyncing = false) }
            recheckAccess()
        }
    }

    private fun canRefresh(): Boolean = mutableState.value.row.let {
        it is HealthConnectRowState.Connected || it is HealthConnectRowState.Failed ||
            (it is HealthConnectRowState.AccessNeeded && it.canRefresh)
    }

    private suspend fun recheckAccess() {
        val checked = runCatching {
            val installed = dependencies.availability()
            val ready = installed == HealthConnectAvailability.Installed
            Triple(installed, ready && dependencies.hasPermissions(), ready && dependencies.hasSleepPermission())
        }
        val failure = checked.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        if (failure != null) {
            logFailure(CHECK_FAILED, failure)
            return
        }
        val (installed, granted, sleepGranted) = checked.getOrThrow()
        availability = installed
        hasPermissions = granted
        hasSleepPermission = sleepGranted
        if (granted && sleepGranted) refused = false
        publish()
    }

    private fun publish() {
        mutableState.update { it.copy(row = currentRow(), nowMs = dependencies.clock.nowUtcEpochMs()) }
    }

    private fun currentRow(): HealthConnectRowState = when (availability) {
        null -> HealthConnectRowState.Checking
        HealthConnectAvailability.NotInstalled -> HealthConnectRowState.NotInstalled
        HealthConnectAvailability.NeedsUpdate -> HealthConnectRowState.NeedsUpdate
        HealthConnectAvailability.Installed -> when {
            !hasPermissions -> HealthConnectRowState.AccessNeeded(refused)
            !hasSleepPermission -> HealthConnectRowState.AccessNeeded(refused, canRefresh = true)
            refreshFailed ?: status.isFailure() -> HealthConnectRowState.Failed(status?.lastSuccessAtMs)
            else -> HealthConnectRowState.Connected(status?.lastSuccessAtMs)
        }
    }

    private fun logRefreshFailure(traceId: TraceId, failure: Throwable) = logFailure(REFRESH_FAILED, failure, traceId)

    private fun logFailure(code: LogEventCode, failure: Throwable, traceId: TraceId? = null) {
        dependencies.logger.log(
            LogRecord(
                traceId = traceId ?: TraceId(dependencies.idGenerator.nextId()),
                utcEpochMs = dependencies.clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = code,
                error = RedactedError.from(failure),
            ),
        )
    }

    private fun SyncStatus?.isFailure(): Boolean = this?.resultCode.let { it != null && it != RESULT_SYNCED }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val RESULT_SYNCED = "synced"
        val REFRESH_FAILED = LogEventCode("ui.health_connect_refresh_failed")
        val CHECK_FAILED = LogEventCode("ui.health_connect_check_failed")
    }
}
