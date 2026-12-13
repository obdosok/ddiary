package com.ddiary.ui.screen.manualglucose

import androidx.lifecycle.ViewModel
import com.ddiary.common.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/** State holder for the Manual Glucose screen (docs/specs/0006-ui-core.md). */
class ManualGlucoseViewModel(private val clock: Clock) : ViewModel() {
    private val effectChannel = Channel<ManualGlucoseUiEffect>(Channel.BUFFERED)
    private val initialNow = nowLocalDateTime()
    private val mutableState = MutableStateFlow(
        ManualGlucoseUiState(
            valueText = "",
            selectedDate = initialNow.toLocalDate(),
            selectedTime = initialNow.toLocalTime(),
            validationError = null,
            readings = ManualGlucoseListState.Loading,
            isSaving = false,
            saveErrorVisible = false,
            pendingOutOfRange = null,
        ),
    )

    val state: StateFlow<ManualGlucoseUiState> = mutableState.asStateFlow()

    val effects: Flow<ManualGlucoseUiEffect> = effectChannel.receiveAsFlow()

    fun onValueChanged(valueText: String) {
        mutableState.update { it.copy(valueText = valueText, validationError = null) }
    }

    fun onDateSelected(date: LocalDate) {
        mutableState.update { it.copy(selectedDate = date) }
    }

    fun onTimeSelected(time: LocalTime) {
        mutableState.update { it.copy(selectedTime = time) }
    }

    private fun nowLocalDateTime(): LocalDateTime =
        Instant.ofEpochMilli(clock.nowUtcEpochMs())
            .atOffset(ZoneOffset.ofTotalSeconds(clock.currentUtcOffsetSeconds()))
            .toLocalDateTime()
}
