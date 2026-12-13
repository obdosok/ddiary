package com.ddiary.ui.screen.manualglucose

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
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.GlucoseInput
import com.ddiary.domain.DomainError
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
import com.ddiary.domain.glucose.MIN_PLAUSIBLE_MG_DL
import com.ddiary.ui.format.GlucoseInputParseResult
import com.ddiary.ui.time.LocalDateTimeConverter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.coroutines.cancellation.CancellationException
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
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
    private val timeConverter: LocalDateTimeConverter,
    private val display: ManualGlucoseDisplay,
) : ViewModel() {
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
    private var pendingSave: PendingSave? = null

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
                    eventTime = timeConverter.toEventTime(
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

    private fun save(input: GlucoseInput, traceId: TraceId) {
        mutableState.update { it.copy(isSaving = true, validationError = null, saveErrorVisible = false) }
        viewModelScope.launch {
            val failure = runCatching { entryService.record(input, traceId) }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) {
                handleSaveFailure(failure, input, traceId)
            } else {
                val now = nowLocalDateTime()
                mutableState.update {
                    it.copy(
                        valueText = "",
                        selectedDate = now.toLocalDate(),
                        selectedTime = now.toLocalTime(),
                        pendingOutOfRange = null,
                    )
                }
                effectChannel.send(ManualGlucoseUiEffect.Saved)
            }
            mutableState.update { it.copy(isSaving = false) }
        }
    }

    // The parser already rejects non-finite and non-positive text, so a service-side rejection
    // stays inline instead of turning into a storage banner (docs/specs/0006-ui-core.md).
    private fun handleSaveFailure(failure: Throwable, input: GlucoseInput, traceId: TraceId) {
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
                logFailure(MANUAL_GLUCOSE_SAVE_FAILED, failure, traceId)
                mutableState.update { it.copy(saveErrorVisible = true) }
            }
        }
    }

    private fun logFailure(eventCode: LogEventCode, failure: Throwable, traceId: TraceId) {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = eventCode,
                error = RedactedError.from(failure),
            ),
        )
    }

    private fun nowLocalDateTime(): LocalDateTime =
        Instant.ofEpochMilli(clock.nowUtcEpochMs())
            .atOffset(ZoneOffset.ofTotalSeconds(clock.currentUtcOffsetSeconds()))
            .toLocalDateTime()

    private data class PendingSave(val input: GlucoseInput, val traceId: TraceId)

    private companion object {
        val MANUAL_GLUCOSE_SAVE_FAILED = LogEventCode("ui.manual_glucose_save_failed")
    }
}
