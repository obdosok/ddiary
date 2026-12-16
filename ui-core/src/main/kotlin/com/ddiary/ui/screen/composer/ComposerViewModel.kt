package com.ddiary.ui.screen.composer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.HistoryRecord
import com.ddiary.diary.ShiftRecordTimeUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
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

/**
 * State holder of the composer sheet: frame, tab, time chip, dirty state, and the Insulin and
 * Glucose forms (docs/specs/ui/0013-home-and-app-shell.md, docs/specs/ui/0001-manual-glucose.md,
 * docs/specs/ui/0002-manual-insulin-logging.md).
 */
class ComposerViewModel(
    dependencies: ComposerDependencies,
    private val time: ManualGlucoseTime,
    private val display: ManualGlucoseDisplay,
    private val insulinFormatter: InsulinDoseFormatter,
) : ViewModel() {
    private val effectChannel = Channel<ComposerUiEffect>(Channel.BUFFERED)
    private val store = ComposerStateStore(
        freshState(anchor = time.nowEventTime(), isOpen = false, display = display),
    )
    private val glucoseRepository = dependencies.glucoseRepository
    private val insulinRepository = dependencies.insulinRepository
    private val logger = dependencies.logger
    private val clock = dependencies.clock
    private val idGenerator = dependencies.idGenerator
    private var loadJob: Job? = null

    val state: StateFlow<ComposerUiState> = store.state
    val effects: Flow<ComposerUiEffect> = effectChannel.receiveAsFlow()
    internal val recordActions = RecordActionsController(
        store = store,
        dependencies = dependencies,
        time = display,
        insulinFormatter = insulinFormatter,
        scope = viewModelScope,
        effectChannel = effectChannel,
    )
    val timeChip = TimeChipController(
        store = store,
        time = time,
        shiftRecordTime = ShiftRecordTimeUseCase(dependencies.clock),
    )
    val glucoseForm = GlucoseFormController(
        store = store,
        environment = GlucoseFormEnvironment(
            entryService = dependencies.glucoseEntryService,
            idGenerator = dependencies.idGenerator,
            logger = dependencies.logger,
            time = time,
            display = display,
            scope = viewModelScope,
            effectChannel = effectChannel,
            onSaved = recordActions::onSaved,
        ),
    )
    val insulinForm = InsulinFormController(
        store = store,
        environment = InsulinFormEnvironment(
            entryService = dependencies.insulinEntryService,
            observeCatalog = dependencies.observeInsulinCatalog,
            observeSites = dependencies.observeInjectionSites,
            resolveDefaultInsulin = dependencies.resolveDefaultInsulin,
            idGenerator = dependencies.idGenerator,
            logger = dependencies.logger,
            time = dependencies.clock,
            formatter = insulinFormatter,
            scope = viewModelScope,
            effectChannel = effectChannel,
            onSaved = recordActions::onSaved,
        ),
    )

    fun onOpened() {
        loadJob?.cancel()
        glucoseForm.clearPendingSave()
        recordActions.onEditorOpened(null)
        store.update { freshState(anchor = time.nowEventTime(), isOpen = true, display = display) }
        insulinForm.onOpened()
    }

    /** Opens the Insulin form for the basal reminder card with the user's scheduled values prefilled. */
    fun onOpenedForBasal(insulinId: String, dose: InsulinUnits) {
        loadJob?.cancel()
        glucoseForm.clearPendingSave()
        recordActions.onEditorOpened(null)
        store.update { freshState(anchor = time.nowEventTime(), isOpen = true, display = display) }
        insulinForm.onOpened(
            basalOpening = InsulinFormOpening(
                category = InsulinCategory.BASAL,
                insulinId = insulinId,
                doseText = insulinFormatter.formatDose(dose),
            ),
        )
    }

    fun onEditOpened(recordId: String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val outcome = runCatching {
                glucoseRepository.findActiveById(recordId)?.let(HistoryRecord::Glucose)
                    ?: insulinRepository.findActiveById(recordId)?.let(HistoryRecord::Insulin)
            }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) {
                logLoadFailure(failure)
                return@launch
            }
            outcome.getOrNull()?.let(::openEdit)
        }
    }

    fun onTabSelected(tab: ComposerTab) {
        if (store.current().editingRecordId != null) return
        store.update { it.copy(selectedTab = tab) }
    }

    /** Returns true when the sheet must stay open, because the discard dialog took over the close. */
    fun onDismissRequested(): Boolean {
        val snapshot = store.current()
        if (snapshot.glucose.isSaving || snapshot.insulin.isSaving || snapshot.isDeleting) return true
        val dirty = snapshot.glucose.valueText != snapshot.glucose.openingValueText ||
            snapshot.insulin.differsFromOpening() ||
            snapshot.time.selected != snapshot.time.opening
        if (dirty) {
            store.update { it.copy(discardDialogVisible = true) }
        } else {
            close()
        }
        return dirty
    }

    fun onDiscardConfirmed() {
        if (store.current().isDeleting) return
        close()
    }

    fun onDiscardDismissed() {
        store.update { it.copy(discardDialogVisible = false) }
    }

    private fun close() {
        glucoseForm.clearPendingSave()
        store.update { it.closed() }
    }

    private fun openEdit(record: HistoryRecord) {
        if (record is HistoryRecord.Meal) return
        glucoseForm.clearPendingSave()
        recordActions.onEditorOpened(record)
        val now = time.nowEventTime()
        val base = freshState(anchor = now, isOpen = true, display = display)
        val glucoseRecord = record as? HistoryRecord.Glucose
        val valueText = glucoseRecord
            ?.let { display.formatter.formatValue(it.reading.value, display.unit) }
            .orEmpty()
        val opening = record.eventTime
        store.update {
            base.copy(
                editingRecordId = record.id,
                selectedTab = if (record is HistoryRecord.Insulin) ComposerTab.INSULIN else ComposerTab.GLUCOSE,
                time = TimeChipState(anchor = now, opening = opening, selected = opening, editing = true),
                glucose = base.glucose.copy(
                    valueText = valueText,
                    openingValueText = valueText,
                    openingValue = glucoseRecord?.reading?.value,
                ),
            )
        }
        if (record is HistoryRecord.Insulin) insulinForm.onOpened(record.record)
    }

    private fun logLoadFailure(failure: Throwable) {
        logManualGlucoseFailure(
            logger = logger,
            utcEpochMs = clock.nowUtcEpochMs(),
            eventCode = RECORD_LOAD_FAILED,
            traceId = TraceId(idGenerator.nextId()),
            failure = failure,
        )
    }

    private companion object {
        val RECORD_LOAD_FAILED = LogEventCode("ui.composer_record_load_failed")
    }
}

private fun freshState(
    anchor: EventTime,
    isOpen: Boolean,
    display: ManualGlucoseDisplay,
): ComposerUiState = ComposerUiState(
    isOpen = isOpen,
    editingRecordId = null,
    selectedTab = ComposerTab.INSULIN,
    time = TimeChipState(
        anchor = anchor,
        opening = anchor,
        selected = anchor,
    ),
    glucose = GlucoseFormUiState(
        valueText = "",
        validationError = null,
        isSaving = false,
        saveErrorVisible = false,
        pendingOutOfRange = null,
        displayUnit = display.unit,
        rangeText = display.rangeText(),
    ),
    insulin = InsulinFormUiState(),
    discardDialogVisible = false,
)

internal class ComposerStateStore(initial: ComposerUiState) {
    private val mutableState = MutableStateFlow(initial)
    val state: StateFlow<ComposerUiState> = mutableState.asStateFlow()

    fun current(): ComposerUiState = mutableState.value

    fun update(transform: (ComposerUiState) -> ComposerUiState) {
        mutableState.update(transform)
    }
}
