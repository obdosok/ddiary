package com.ddiary.ui.screen.composer

import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.diary.GlucoseEdit
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.GlucoseInput
import com.ddiary.diary.RecordType
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
import com.ddiary.domain.glucose.MIN_PLAUSIBLE_MG_DL
import com.ddiary.ui.format.GlucoseInputParseResult
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseOutOfRangeConfirmation
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.screen.manualglucose.ManualGlucoseValidationError
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Glucose-form actions of the composer sheet: parsing, validation, the out-of-range confirmation,
 * one trace reference per Save, and failure logging through the existing helpers
 * (docs/specs/ui/0001-manual-glucose.md, docs/specs/0006-ui-core.md).
 */
class GlucoseFormController internal constructor(
    private val store: ComposerStateStore,
    private val environment: GlucoseFormEnvironment,
) {
    private val entryService = environment.entryService
    private val idGenerator = environment.idGenerator
    private val logger = environment.logger
    private val time = environment.time
    private val display = environment.display
    private val scope = environment.scope
    private val effectChannel = environment.effectChannel
    private var pendingSave: PendingSave? = null

    fun onValueChanged(valueText: String) {
        updateGlucose { it.copy(valueText = valueText, validationError = null) }
    }

    fun onSaveClicked() {
        val snapshot = store.current()
        if (snapshot.glucose.isSaving || snapshot.isDeleting) return
        val recordId = snapshot.editingRecordId
        val openingValue = snapshot.glucose.openingValue
        if (recordId != null && openingValue != null &&
            snapshot.glucose.valueText == snapshot.glucose.openingValueText
        ) {
            if (snapshot.time.selected == snapshot.time.opening) {
                store.update { it.closed() }
            } else {
                save(
                    PendingSave(
                        recordId = recordId,
                        mgDl = openingValue.mgDl,
                        eventTime = snapshot.time.selected,
                        traceId = TraceId(idGenerator.nextId()),
                    ),
                )
            }
            return
        }
        when (val parsed = display.formatter.parse(snapshot.glucose.valueText, display.unit)) {
            GlucoseInputParseResult.Empty ->
                setValidationError(ManualGlucoseValidationError.REQUIRED)

            GlucoseInputParseResult.NotANumber ->
                setValidationError(ManualGlucoseValidationError.NOT_A_NUMBER)

            GlucoseInputParseResult.NotPositive ->
                setValidationError(ManualGlucoseValidationError.NOT_POSITIVE)

            is GlucoseInputParseResult.Valid -> {
                val unchanged = snapshot.glucose.valueText == snapshot.glucose.openingValueText &&
                    snapshot.time.selected == snapshot.time.opening
                if (recordId != null && unchanged) {
                    store.update { it.closed() }
                } else {
                    save(
                        PendingSave(
                            recordId = recordId,
                            mgDl = parsed.value.mgDl,
                            eventTime = snapshot.time.selected,
                            traceId = TraceId(idGenerator.nextId()),
                        ),
                    )
                }
            }
        }
    }

    fun onOutOfRangeConfirmed() {
        val pending = pendingSave ?: return
        pendingSave = null
        updateGlucose { it.copy(pendingOutOfRange = null) }
        save(pending.copy(confirmed = true))
    }

    fun onOutOfRangeDismissed() {
        pendingSave = null
        updateGlucose { it.copy(pendingOutOfRange = null) }
    }

    fun clearPendingSave() {
        pendingSave = null
    }

    private fun setValidationError(error: ManualGlucoseValidationError) {
        updateGlucose { it.copy(validationError = error, saveErrorVisible = false) }
    }

    private fun save(pending: PendingSave) {
        updateGlucose { it.copy(isSaving = true, validationError = null, saveErrorVisible = false) }
        scope.launch {
            val outcome = runCatching {
                val recordId = pending.recordId
                if (recordId == null) {
                    entryService.record(
                        GlucoseInput(
                            mgDl = pending.mgDl,
                            eventTime = pending.eventTime,
                            source = SourceId.MANUAL,
                            outOfRangeConfirmed = pending.confirmed,
                        ),
                        pending.traceId,
                    )
                } else {
                    entryService.edit(
                        id = recordId,
                        input = GlucoseEdit(
                            mgDl = pending.mgDl,
                            eventTime = pending.eventTime,
                            outOfRangeConfirmed = pending.confirmed,
                        ),
                        traceId = pending.traceId,
                    )
                }
            }
            updateGlucose { it.copy(isSaving = false) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure == null) {
                val saved = outcome.getOrThrow()
                pendingSave = null
                updateGlucose { it.copy(pendingOutOfRange = null) }
                environment.onSaved(RecordType.GLUCOSE, saved.id, pending.recordId != null)
                store.update { it.closed() }
                effectChannel.send(ComposerUiEffect.Saved)
            } else {
                onSaveFailure(pending = pending, failure = failure)
            }
        }
    }

    private fun onSaveFailure(pending: PendingSave, failure: Throwable) {
        when (failure) {
            is DomainError.NotFound -> {
                pendingSave = null
                updateGlucose { it.copy(pendingOutOfRange = null) }
                store.update { it.closed() }
            }

            is DomainError.Validation -> when (failure.field) {
                DomainError.Field.OUT_OF_RANGE_CONFIRMATION -> {
                    pendingSave = pending
                    val confirmation = ManualGlucoseOutOfRangeConfirmation(display.rangeText())
                    updateGlucose { it.copy(pendingOutOfRange = confirmation) }
                }

                DomainError.Field.GLUCOSE_VALUE ->
                    setValidationError(ManualGlucoseValidationError.NOT_A_NUMBER)

                DomainError.Field.EVENT_TIME,
                DomainError.Field.INSULIN_UNITS,
                DomainError.Field.INSULIN_ID,
                DomainError.Field.INJECTION_SIDE,
                DomainError.Field.AIR_SHOT,
                DomainError.Field.MEAL_COMPONENTS,
                DomainError.Field.PORTION_FACTOR,
                DomainError.Field.MEAL_SOURCE,
                DomainError.Field.ACTIVITY_DURATION,
                DomainError.Field.ACTIVITY_NOTE,
                DomainError.Field.ACTIVITY_SOURCE,
                -> updateGlucose { it.copy(saveErrorVisible = true) }
            }

            is DomainError.Storage -> updateGlucose { it.copy(saveErrorVisible = true) }

            else -> {
                // A failure the entry service did not log: the form logs it once, redacted (ADR 0008).
                logManualGlucoseFailure(
                    logger = logger,
                    utcEpochMs = time.nowUtcEpochMs(),
                    eventCode = SAVE_FAILED,
                    traceId = pending.traceId,
                    failure = failure,
                )
                updateGlucose { it.copy(saveErrorVisible = true) }
            }
        }
    }

    private fun updateGlucose(transform: (GlucoseFormUiState) -> GlucoseFormUiState) {
        store.update { it.copy(glucose = transform(it.glucose)) }
    }

    private data class PendingSave(
        val recordId: String?,
        val mgDl: Double,
        val eventTime: EventTime,
        val traceId: TraceId,
        val confirmed: Boolean = false,
    )

    private companion object {
        val SAVE_FAILED = LogEventCode("ui.manual_glucose_save_failed")
    }
}

internal data class GlucoseFormEnvironment(
    val entryService: GlucoseEntryService,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val time: ManualGlucoseTime,
    val display: ManualGlucoseDisplay,
    val scope: CoroutineScope,
    val effectChannel: Channel<ComposerUiEffect>,
    val onSaved: (RecordType, String, Boolean) -> Unit,
)

internal fun ManualGlucoseDisplay.rangeText(): String =
    formatter.formatRange(MIN_PLAUSIBLE_MG_DL, MAX_PLAUSIBLE_MG_DL, unit)
