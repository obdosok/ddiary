package com.ddiary.ui.full.settings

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
import com.ddiary.insights.AlertSettings
import com.ddiary.insights.LevelBSettingsStore
import com.ddiary.insights.ObserveTargetRangeUseCase
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val ALERT_SETTINGS_WRITE_FAILED = LogEventCode("ui.alert_settings_write_failed")

/**
 * State holder of the glucose alert settings (UI spec 0017): the stored settings and the target
 * range bounds, and one single-field save per change. The shown values always come from the store,
 * so a failed save keeps the previous value; a failure is logged once, redacted and with no values
 * (ADR 0008).
 */
class GlucoseAlertSettingsViewModel(
    private val store: LevelBSettingsStore,
    observeTargetRange: ObserveTargetRangeUseCase,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
) : ViewModel() {
    private val mutableState = MutableStateFlow(GlucoseAlertSettingsUiState())

    val state: StateFlow<GlucoseAlertSettingsUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            store.observeAlertSettings().collect { settings -> mutableState.update { it.copy(settings = settings) } }
        }
        viewModelScope.launch {
            observeTargetRange().collect { range -> mutableState.update { it.copy(range = range) } }
        }
    }

    fun onLowEnabledChanged(enabled: Boolean) = save { it.copy(lowEnabled = enabled) }

    fun onHighEnabledChanged(enabled: Boolean) = save { it.copy(highEnabled = enabled) }

    fun onRescuePauseEnabledChanged(enabled: Boolean) =
        save { it.copy(rescuePauseMinutes = if (enabled) DEFAULT_RESCUE_PAUSE_MINUTES else null) }

    fun onPickerOpen(picker: AlertPicker) = mutableState.update { it.copy(picker = picker) }

    fun onPickerCancel() = mutableState.update { it.copy(picker = null) }

    fun onPickerChosen(value: Int?) {
        val picker = mutableState.value.picker ?: return
        mutableState.update { it.copy(picker = null) }
        save { picker.apply(it, value) }
    }

    private fun save(change: (AlertSettings) -> AlertSettings) {
        val next = change(mutableState.value.settings)
        mutableState.update { it.copy(saveFailed = false) }
        viewModelScope.launch {
            val failure = runCatching { store.saveAlertSettings(next) }.exceptionOrNull() ?: return@launch
            if (failure is CancellationException || failure is Error) throw failure
            logger.log(
                LogRecord(
                    traceId = TraceId(idGenerator.nextId()),
                    utcEpochMs = clock.nowUtcEpochMs(),
                    severity = Severity.ERROR,
                    eventCode = ALERT_SETTINGS_WRITE_FAILED,
                    error = RedactedError.from(failure),
                ),
            )
            mutableState.update { it.copy(saveFailed = true) }
        }
    }
}
