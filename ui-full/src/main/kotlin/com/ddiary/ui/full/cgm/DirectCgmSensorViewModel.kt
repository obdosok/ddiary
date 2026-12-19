package com.ddiary.ui.full.cgm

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
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val HOLD_PHONE_TIMEOUT_MS = 30_000L
private val SCAN_FAILED_CODE = LogEventCode("ui.cgm_direct_scan_failed")

/**
 * State holder of the Direct CGM sensor screen (UI spec 0010): mirrors the port's live model,
 * runs a scan, and enables streaming only through [onTakeOverConfirm] after the takeover dialog.
 */
class DirectCgmSensorViewModel(
    private val port: DirectCgmSensorPort,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DirectCgmUiState())
    private val effectChannel = Channel<BackfillDone>(Channel.BUFFERED)
    private var holdTimeout: Job? = null

    val state: StateFlow<DirectCgmUiState> = mutableState.asStateFlow()
    val effects: Flow<BackfillDone> = effectChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            port.model.collect { model -> mutableState.update { it.copy(model = model) } }
        }
    }

    /** Also the handler of **New sensor**: both only show the scan hint and wait for a tag. */
    fun onScanAgain() {
        val current = mutableState.value
        if (current.scan != ScanProgress.Idle) return
        when (current.model.oop2) {
            Oop2Status.NotInstalled -> mutableState.update { it.copy(error = DirectCgmError.Oop2NotInstalled) }
            Oop2Status.SignatureChanged ->
                mutableState.update { it.copy(dialog = DirectCgmDialog.Oop2SignatureChanged) }
            Oop2Status.Pinned -> startScan()
        }
    }

    fun onReviewOop2() {
        mutableState.update { it.copy(dialog = DirectCgmDialog.Oop2SignatureChanged) }
    }

    fun onTrustOop2() {
        if (mutableState.value.dialog != DirectCgmDialog.Oop2SignatureChanged) return
        mutableState.update { it.copy(dialog = null) }
        viewModelScope.launch { port.trustNewOop2Signature() }
    }

    fun onReleaseClick() {
        mutableState.update { it.copy(dialog = DirectCgmDialog.Release) }
    }

    fun onReleaseConfirm() {
        if (mutableState.value.dialog != DirectCgmDialog.Release) return
        mutableState.update { it.copy(dialog = null, error = null) }
        viewModelScope.launch { port.release() }
    }

    fun onTakeOverConfirm() {
        val dialog = mutableState.value.dialog as? DirectCgmDialog.TakeOver ?: return
        mutableState.update { it.copy(dialog = null, scan = ScanProgress.Reading) }
        viewModelScope.launch { finish(runPort { port.takeOver(dialog.serial) }) }
    }

    fun onDialogDismissed() {
        mutableState.update { it.copy(dialog = null) }
    }

    private fun startScan() {
        mutableState.update { it.copy(scan = ScanProgress.HoldPhone, error = null) }
        var scan: Job? = null
        holdTimeout = viewModelScope.launch {
            delay(HOLD_PHONE_TIMEOUT_MS)
            scan?.cancel()
            mutableState.update { it.copy(scan = ScanProgress.Idle) }
        }
        scan = viewModelScope.launch {
            finish(
                runPort {
                    port.scan(onTagRead = {
                        holdTimeout?.cancel()
                        mutableState.update { it.copy(scan = ScanProgress.Reading) }
                    })
                },
            )
        }
    }

    private suspend fun finish(outcome: ScanOutcome) {
        holdTimeout?.cancel()
        mutableState.update { current ->
            when (outcome) {
                is ScanOutcome.NeedsTakeover ->
                    current.copy(scan = ScanProgress.Idle, dialog = DirectCgmDialog.TakeOver(outcome.serial))
                is ScanOutcome.Failed -> current.copy(scan = ScanProgress.Idle, error = outcome.error)
                is ScanOutcome.Done -> current.copy(scan = ScanProgress.Idle, error = null)
            }
        }
        if (outcome is ScanOutcome.Done) effectChannel.send(BackfillDone(outcome.historyPoints))
    }

    private suspend fun runPort(call: suspend () -> ScanOutcome): ScanOutcome {
        val outcome = runCatching { call() }
        val failure = outcome.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        if (failure != null) {
            logger.log(
                LogRecord(
                    traceId = TraceId(idGenerator.nextId()),
                    utcEpochMs = clock.nowUtcEpochMs(),
                    severity = Severity.ERROR,
                    eventCode = SCAN_FAILED_CODE,
                    error = RedactedError.from(failure),
                ),
            )
        }
        return outcome.getOrDefault(ScanOutcome.Failed(DirectCgmError.ScanFailed))
    }
}
