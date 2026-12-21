package com.ddiary.ui.full.model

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
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val LOAD_FAILED_CODE = LogEventCode("ui.model_params_load_failed")
private val SAVE_FAILED_CODE = LogEventCode("ui.model_params_save_failed")

/**
 * State holder of the model parameters screen (UI spec 0019): the observed model, the open dialog, its
 * validation before any port call, and the save. A failure is logged redacted, never with a value.
 */
class ModelParametersViewModel(
    private val port: ModelParametersPort,
    formatter: GlucoseFormatter,
    locale: Locale,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
) : ViewModel() {
    private val dialogs = ModelDialogs(ModelInput(formatter, locale))
    private val mutableState = MutableStateFlow(ModelParametersUiState())
    private val effectChannel = Channel<ModelParametersEffect>(Channel.BUFFERED)
    private var loadJob: Job? = null

    val state: StateFlow<ModelParametersUiState> = mutableState.asStateFlow()
    val effects: Flow<ModelParametersEffect> = effectChannel.receiveAsFlow()

    init {
        onRetry()
    }

    /** Starts (or restarts) the read of the model; a failed read shows the error until the next try. */
    fun onRetry() {
        loadJob?.cancel()
        mutableState.update { it.copy(loadFailed = false) }
        loadJob = viewModelScope.launch {
            port.model
                .catch { failure ->
                    if (failure is Error) throw failure
                    report(LOAD_FAILED_CODE, failure)
                    mutableState.update { state -> state.copy(loadFailed = true) }
                }
                .collect { model -> mutableState.update { it.copy(model = model, loadFailed = false) } }
        }
    }

    fun onOpen(target: ModelDialogTarget, unit: DisplayUnit) {
        val model = mutableState.value.model ?: return
        val dialog = dialogs.open(target, unit, model) ?: return
        mutableState.update { it.copy(dialog = dialog) }
    }

    fun onTextChanged(text: String) = editDialog { it.copy(text = text, error = null, saveFailed = false) }

    fun onDurationChanged(text: String) =
        editDialog { it.copy(durationText = text, durationError = null, saveFailed = false) }

    private fun editDialog(change: (ModelDialogState) -> ModelDialogState) = mutableState.update { state ->
        val dialog = state.dialog
        if (dialog == null || dialog.saving) state else state.copy(dialog = change(dialog))
    }

    fun onCancel() = mutableState.update { state ->
        if (state.dialog?.saving == true) state else state.copy(dialog = null)
    }

    /** Validates the typed text, then writes; an invalid value keeps the dialog open and writes nothing. */
    fun onSave() {
        val dialog = mutableState.value.dialog ?: return
        if (dialog.saving) return
        when (val check = dialogs.check(dialog)) {
            is DialogCheck.Invalid -> editDialog { it.copy(error = check.error, durationError = check.durationError) }
            is DialogCheck.Write -> write(dialog) { check.store(port) }
        }
    }

    /** Clears the value of the open dialog: "Clear" of the weight, "Use default" of the others. */
    fun onClearOrUseDefault() {
        val dialog = mutableState.value.dialog ?: return
        if (dialog.saving) return
        val clear = dialogs.clear(dialog.target)
        write(dialog) { clear(port) }
    }

    private fun write(dialog: ModelDialogState, store: suspend () -> Unit) {
        mutableState.update { it.copy(dialog = dialog.copy(saving = true, saveFailed = false)) }
        viewModelScope.launch {
            val failure = runCatching { store() }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure == null) {
                mutableState.update { it.copy(dialog = null) }
                effectChannel.send(ModelParametersEffect.Saved)
            } else {
                report(SAVE_FAILED_CODE, failure)
                mutableState.update { state ->
                    state.copy(dialog = state.dialog?.copy(saving = false, saveFailed = true))
                }
            }
        }
    }

    private fun report(code: LogEventCode, failure: Throwable) = logger.log(
        LogRecord(
            traceId = TraceId(idGenerator.nextId()),
            utcEpochMs = clock.nowUtcEpochMs(),
            severity = Severity.ERROR,
            eventCode = code,
            error = RedactedError.from(failure),
        ),
    )
}
