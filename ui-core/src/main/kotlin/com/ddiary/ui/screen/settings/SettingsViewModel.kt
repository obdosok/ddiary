package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.IdGenerator
import com.ddiary.common.TraceId
import com.ddiary.diary.ObserveBasalScheduleUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.UpdateDisplayUnitUseCase
import com.ddiary.domain.glucose.DisplayUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State holder of Settings: observes the display unit and forwards unit changes (UI spec 0005). */
class SettingsViewModel(
    private val observeDisplayUnit: ObserveDisplayUnitUseCase,
    private val updateDisplayUnit: UpdateDisplayUnitUseCase,
    private val observeInsulinCatalog: ObserveInsulinCatalogUseCase,
    private val idGenerator: IdGenerator,
    observeBasalSchedule: ObserveBasalScheduleUseCase,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState())

    val state: StateFlow<SettingsUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            observeDisplayUnit().collect { unit ->
                mutableState.update { it.copy(displayUnit = unit) }
            }
        }
        viewModelScope.launch {
            observeInsulinCatalog().collect { entries ->
                val visibleNames = entries
                    .filterNot { entry -> entry.isHidden }
                    .map { entry -> entry.name }
                mutableState.update { it.copy(visibleInsulinNames = visibleNames) }
            }
        }
        viewModelScope.launch {
            observeBasalSchedule().collect { schedule ->
                mutableState.update { it.copy(basalSchedule = schedule) }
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
