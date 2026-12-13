package com.ddiary.ui.screen.manualglucose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.GlucoseInput
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.domain.DomainError
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
import com.ddiary.domain.glucose.MIN_PLAUSIBLE_MG_DL
import com.ddiary.ui.format.GlucoseInputParseResult
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State holder for the Manual Glucose screen (docs/specs/0006-ui-core.md). */
class ManualGlucoseViewModel(
    private val entryService: GlucoseEntryService,
    private val observeReadings: ObserveGlucoseReadingsUseCase,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
    private val time: ManualGlucoseTime,
    private val display: ManualGlucoseDisplay,
) : ViewModel() {
    private val effectChannel = Channel<ManualGlucoseUiEffect>(Channel.BUFFERED)
    private val initialNow = time.nowLocalDateTime()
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
            datePickerVisible = false,
            timePickerVisible = false,
            displayUnit = display.unit,
        ),
    )
    private var pendingSave: PendingSave? = null
    private var observationJob: Job? = null

    val state: StateFlow<ManualGlucoseUiState> = mutableState.asStateFlow()
    val effects: Flow<ManualGlucoseUiEffect> = effectChannel.receiveAsFlow()

    init {
        onRetryLoad()
    }

    fun onValueChanged(valueText: String) {
        mutableState.update { it.copy(valueText = valueText, validationError = null) }
    }

    fun onDateSelected(date: LocalDate) {
        mutableState.update { it.copy(selectedDate = date, datePickerVisible = false) }
    }

    fun onTimeSelected(time: LocalTime) {
        mutableState.update { it.copy(selectedTime = time, timePickerVisible = false) }
    }

    fun onDatePickerVisibilityChanged(visible: Boolean) {
        mutableState.update { it.copy(datePickerVisible = visible) }
    }

    fun onTimePickerVisibilityChanged(visible: Boolean) {
        mutableState.update { it.copy(timePickerVisible = visible) }
    }

    fun onSaveClicked() {
        val snapshot = mutableState.value
        if (snapshot.isSaving) return
        when (val parsed = display.formatter.parse(snapshot.valueText, display.unit)) {
            GlucoseInputParseResult.Empty ->
                mutableState.update {
                    it.copy(validationError = ManualGlucoseValidationError.REQUIRED, saveErrorVisible = false)
                }

            GlucoseInputParseResult.NotANumber -> mutableState.update {
                it.copy(validationError = ManualGlucoseValidationError.NOT_A_NUMBER, saveErrorVisible = false)
            }

            GlucoseInputParseResult.NotPositive -> mutableState.update {
                it.copy(validationError = ManualGlucoseValidationError.NOT_POSITIVE, saveErrorVisible = false)
            }

            is GlucoseInputParseResult.Valid -> {
                val traceId = TraceId(idGenerator.nextId())
                val input = GlucoseInput(
                    mgDl = parsed.value.mgDl,
                    eventTime = time.toEventTime(
                        LocalDateTime.of(snapshot.selectedDate, snapshot.selectedTime),
                    ),
                    source = SourceId.MANUAL,
                    externalId = null,
                    sourceFlag = null,
                    outOfRangeConfirmed = false,
                )
                save(input, traceId)
            }
        }
    }

    fun onOutOfRangeConfirmed() {
        val pending = pendingSave ?: return
        pendingSave = null
        mutableState.update { it.copy(pendingOutOfRange = null) }
        save(pending.input.copy(outOfRangeConfirmed = true), pending.traceId)
    }

    fun onOutOfRangeDismissed() {
        pendingSave = null
        mutableState.update { it.copy(pendingOutOfRange = null) }
    }

    fun onRetryLoad() {
        observationJob?.cancel()
        val traceId = TraceId(idGenerator.nextId())
        mutableState.update { it.copy(readings = ManualGlucoseListState.Loading) }
        observationJob = viewModelScope.launch {
            val failure = runCatching {
                observeReadings().collect { readings ->
                    val rows = readings
                        .sortedWith(
                            compareByDescending<GlucoseReading> { it.eventTime.utcEpochMs }
                                .thenByDescending { it.id },
                        )
                        .map { reading ->
                            ManualGlucoseRow(
                                id = reading.id,
                                valueText = display.formatter.format(reading.value, display.unit),
                                eventTimeText = display.formatter.formatEventTime(reading.eventTime),
                                isOutOfRange = reading.status == GlucosePlausibilityStatus.OUT_OF_RANGE,
                            )
                        }
                    mutableState.update { it.copy(readings = ManualGlucoseListState.Loaded(rows)) }
                }
            }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) {
                logManualGlucoseFailure(
                    logger = logger,
                    utcEpochMs = time.nowUtcEpochMs(),
                    eventCode = MANUAL_GLUCOSE_LIST_FAILED,
                    traceId = traceId,
                    failure = failure,
                )
                mutableState.update { it.copy(readings = ManualGlucoseListState.Error) }
            }
        }
    }

    private fun save(input: GlucoseInput, traceId: TraceId) {
        mutableState.update { it.copy(isSaving = true, validationError = null, saveErrorVisible = false) }
        viewModelScope.launch {
            val failure = runCatching { entryService.record(input, traceId) }.exceptionOrNull()
            mutableState.update { it.copy(isSaving = false) }
            if (failure is CancellationException || failure is Error) throw failure
            if (failure == null) {
                val now = time.nowLocalDateTime()
                mutableState.update {
                    it.copy(
                        valueText = "",
                        selectedDate = now.toLocalDate(),
                        selectedTime = now.toLocalTime(),
                        pendingOutOfRange = null,
                    )
                }
                effectChannel.send(ManualGlucoseUiEffect.Saved)
            } else {
                // The parser already rejects non-finite and non-positive text, so a service-side
                // rejection stays inline instead of turning into a storage banner (docs/specs/0006-ui-core.md).
                when (failure) {
                    is DomainError.Validation -> when (failure.field) {
                        DomainError.Field.OUT_OF_RANGE_CONFIRMATION -> {
                            pendingSave = PendingSave(input, traceId)
                            val rangeText = display.formatter.formatRange(
                                MIN_PLAUSIBLE_MG_DL,
                                MAX_PLAUSIBLE_MG_DL,
                                display.unit,
                            )
                            mutableState.update {
                                it.copy(pendingOutOfRange = ManualGlucoseOutOfRangeConfirmation(rangeText))
                            }
                        }

                        DomainError.Field.GLUCOSE_VALUE -> mutableState.update {
                            it.copy(validationError = ManualGlucoseValidationError.NOT_A_NUMBER)
                        }

                        DomainError.Field.EVENT_TIME -> mutableState.update { it.copy(saveErrorVisible = true) }
                    }

                    is DomainError.Storage -> mutableState.update { it.copy(saveErrorVisible = true) }

                    else -> {
                        logManualGlucoseFailure(
                            logger = logger,
                            utcEpochMs = time.nowUtcEpochMs(),
                            eventCode = MANUAL_GLUCOSE_SAVE_FAILED,
                            traceId = traceId,
                            failure = failure,
                        )
                        mutableState.update { it.copy(saveErrorVisible = true) }
                    }
                }
            }
        }
    }

    private data class PendingSave(val input: GlucoseInput, val traceId: TraceId)

    private companion object {
        val MANUAL_GLUCOSE_LIST_FAILED = LogEventCode("ui.manual_glucose_list_failed")
        val MANUAL_GLUCOSE_SAVE_FAILED = LogEventCode("ui.manual_glucose_save_failed")
    }
}
