package com.ddiary.ui.full.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.IdGenerator
import com.ddiary.common.TraceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.ObserveTargetRangeUseCase
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TargetRangeCheck
import com.ddiary.insights.UpdateTargetRangeResult
import com.ddiary.insights.UpdateTargetRangeUseCase
import com.ddiary.insights.validateTargetRange
import com.ddiary.ui.format.GlucoseFormatter
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of the full Settings target range: observed range, the dialog's typed values and
 * validation, and the guarded save (UI spec 0014; docs/specs/0007-insights.md section 1).
 */
class TargetRangeViewModel(
    observeTargetRange: ObserveTargetRangeUseCase,
    private val updateTargetRange: UpdateTargetRangeUseCase,
    private val idGenerator: IdGenerator,
    private val formatter: GlucoseFormatter,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TargetRangeUiState())
    private var sessionCounter = 0L
    private var activeSession = 0L
    private var openingRange = TargetRange.DEFAULT
    private var openingLowText = ""
    private var openingHighText = ""

    val state: StateFlow<TargetRangeUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            observeTargetRange().collect { range ->
                mutableState.update { it.copy(range = range) }
            }
        }
    }

    fun onOpen(unit: DisplayUnit) {
        val range = mutableState.value.range
        val lowText = formatter.formatValue(range.low, unit)
        val highText = formatter.formatValue(range.high, unit)
        sessionCounter += 1
        activeSession = sessionCounter
        openingRange = range
        openingLowText = lowText
        openingHighText = highText
        val dialog = TargetRangeDialogState(
            lowText = lowText,
            highText = highText,
            unit = unit,
            validation = validateTexts(lowText, highText, unit),
        )
        mutableState.update { it.copy(dialog = dialog) }
    }

    fun onLowChanged(text: String) = updateDialog { dialog ->
        dialog.copy(lowText = text, saveError = false).validated()
    }

    fun onHighChanged(text: String) = updateDialog { dialog ->
        dialog.copy(highText = text, saveError = false).validated()
    }

    fun onReset() {
        val current = mutableState.value.dialog ?: return
        if (current.saving) return
        val unit = current.unit
        val lowText = formatter.formatValue(TargetRange.DEFAULT.low, unit)
        val highText = formatter.formatValue(TargetRange.DEFAULT.high, unit)
        openingRange = TargetRange.DEFAULT
        openingLowText = lowText
        openingHighText = highText
        mutableState.update { state ->
            val dialog = state.dialog ?: return@update state
            state.copy(
                dialog = dialog.copy(lowText = lowText, highText = highText, saveError = false).validated(),
            )
        }
    }

    fun onCancel() {
        val current = mutableState.value.dialog ?: return
        if (current.saving) return
        activeSession = 0
        mutableState.update { it.copy(dialog = null) }
    }

    fun onSaveClicked() {
        val dialog = mutableState.value.dialog
        if (dialog == null || dialog.saving) return
        val range = resolveRange(dialog) ?: return
        val session = activeSession
        val traceId = TraceId(idGenerator.nextId())
        mutableState.update { it.copy(dialog = dialog.copy(saving = true, saveError = false)) }
        viewModelScope.launch {
            val outcome = runCatching { updateTargetRange(range, traceId) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            val result = if (failure != null) UpdateTargetRangeResult.StorageFailed else outcome.getOrThrow()
            if (activeSession == session) {
                when (result) {
                    UpdateTargetRangeResult.Saved -> {
                        activeSession = 0
                        mutableState.update { it.copy(dialog = null) }
                    }
                    UpdateTargetRangeResult.StorageFailed -> mutableState.update { state ->
                        state.copy(dialog = state.dialog?.copy(saving = false, saveError = true))
                    }
                }
            }
        }
    }

    private fun updateDialog(transform: (TargetRangeDialogState) -> TargetRangeDialogState) {
        val current = mutableState.value.dialog ?: return
        if (current.saving) return
        mutableState.update { state ->
            val dialog = state.dialog ?: return@update state
            state.copy(dialog = transform(dialog))
        }
    }

    private fun resolveRange(dialog: TargetRangeDialogState): TargetRange? {
        val validated = dialog.validation as? TargetRangeCheck.Valid ?: return null
        val low = if (dialog.lowText == openingLowText) openingRange.low else validated.range.low
        val high = if (dialog.highText == openingHighText) openingRange.high else validated.range.high
        return try {
            TargetRange(low, high)
        } catch (ignored: IllegalArgumentException) {
            mutableState.update { state ->
                state.copy(dialog = state.dialog?.copy(validation = TargetRangeCheck.Invalid(null, null, true)))
            }
            null
        }
    }

    private fun validateTexts(lowText: String, highText: String, unit: DisplayUnit): TargetRangeCheck =
        validateTargetRange(
            low = formatter.parseDisplayValue(lowText),
            high = formatter.parseDisplayValue(highText),
            unit = unit,
        )

    private fun TargetRangeDialogState.validated(): TargetRangeDialogState =
        copy(validation = validateTexts(lowText, highText, unit))
}
