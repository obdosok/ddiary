package com.ddiary.ui.full.calibration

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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val UPDATE_FAILED_CODE = LogEventCode("ui.calibration_update_failed")

/**
 * State holder of the calibration card and the Settings switch (UI spec 0011): a change applies at
 * once, there is no Save; the switches follow the port's model, so a failed change leaves them where
 * they were.
 */
class CalibrationViewModel(
    private val port: CalibrationPort,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
) : ViewModel() {
    private val mutableState = MutableStateFlow(CalibrationUiState())
    private val effectChannel = Channel<CalibrationEffect>(Channel.BUFFERED)

    val state: StateFlow<CalibrationUiState> = mutableState.asStateFlow()
    val effects: Flow<CalibrationEffect> = effectChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            port.model.collect { model -> mutableState.update { it.copy(model = model) } }
        }
    }

    fun onUseChanged(recordId: String, use: Boolean) {
        if (recordId in mutableState.value.updating) return
        mutableState.update { it.copy(updating = it.updating + recordId) }
        viewModelScope.launch {
            val effect = attempt { port.setExcluded(recordId, excluded = !use) }
            mutableState.update { it.copy(updating = it.updating - recordId) }
            effectChannel.send(effect)
        }
    }

    /** Turning off asks first; turning on applies at once. */
    fun onSettingChanged(enabled: Boolean) {
        if (enabled) {
            viewModelScope.launch { effectChannel.send(attempt { port.setEnabled(true) }) }
        } else {
            mutableState.update { it.copy(offDialog = true) }
        }
    }

    fun onOffConfirmed() {
        if (!mutableState.value.offDialog) return
        mutableState.update { it.copy(offDialog = false) }
        viewModelScope.launch { effectChannel.send(attempt { port.setEnabled(false) }) }
    }

    fun onOffDismissed() {
        mutableState.update { it.copy(offDialog = false) }
    }

    private suspend fun attempt(change: suspend () -> Unit): CalibrationEffect {
        val outcome = runCatching { change() }
        val failure = outcome.exceptionOrNull() ?: return CalibrationEffect.ValuesUpdated
        if (failure is CancellationException || failure is Error) throw failure
        logger.log(
            LogRecord(
                traceId = TraceId(idGenerator.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = UPDATE_FAILED_CODE,
                error = RedactedError.from(failure),
            ),
        )
        return CalibrationEffect.UpdateFailed
    }
}
