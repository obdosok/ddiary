package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.IdGenerator
import com.ddiary.common.TraceId
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.UpdateDisplayUnitUseCase
import com.ddiary.domain.glucose.DisplayUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of Settings: observes the stored display unit and forwards unit changes
 * (docs/specs/ui/0005-settings-and-basal-reminder.md). Failed writes are logged by the use case.
 */
class SettingsViewModel(
    private val observeDisplayUnit: ObserveDisplayUnitUseCase,
    private val updateDisplayUnit: UpdateDisplayUnitUseCase,
    private val idGenerator: IdGenerator,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState())

    val state: StateFlow<SettingsUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            observeDisplayUnit().collect { unit ->
                mutableState.update { it.copy(displayUnit = unit) }
            }
        }
    }

    fun onDisplayUnitSelected(unit: DisplayUnit) {
        val traceId = TraceId(idGenerator.nextId())
        viewModelScope.launch {
            val failure = runCatching { updateDisplayUnit(unit, traceId) }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            mutableState.update { it.copy(saveError = failure != null) }
        }
    }
}
