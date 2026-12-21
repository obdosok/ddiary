package com.ddiary.ui.screen.composer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.HistoryRecord
import com.ddiary.diary.ShiftRecordTimeUseCase
import com.ddiary.diary.SuggestTogetherUseCase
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
    private val mealFormatter: MealNumberFormatter,
) : ViewModel() {
    private val effectChannel = Channel<ComposerUiEffect>(Channel.BUFFERED)
    private val store = ComposerStateStore(
        freshState(anchor = time.nowEventTime(), isOpen = false, display = display),
        onClosed = {
            mealForm.onClosed()
            repeatMeal.invalidate()
        },
    )
    private val glucoseRepository = dependencies.glucoseRepository
    private val insulinRepository = dependencies.insulinRepository
    private val mealRepository = dependencies.mealRepository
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
        formatters = RecordFormatters(insulinFormatter, mealFormatter),
        scope = viewModelScope,
        effectChannel = effectChannel,
    )
    internal val repeatMeal: RepeatMealController = RepeatMealController(
        store = store,
        dependencies = dependencies,
        scope = viewModelScope,
        onDraft = { draft ->
            glucoseForm.clearPendingSave()
            recordActions.onEditorOpened(null)
            store.update { freshState(anchor = draft.eventTime, isOpen = true, display = display) }
            insulinForm.onOpened()
            mealForm.openRepeat(draft)
        },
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
    val activityForm = ActivityFormController(
        store = store,
        formatTime = insulinFormatter::formatTime,
        environment = ActivityFormEnvironment(
            ports = dependencies.activity,
            idGenerator = dependencies.idGenerator,
            logger = dependencies.logger,
            time = time,
            scope = viewModelScope,
            effectChannel = effectChannel,
            onSaved = { id, previous -> recordActions.pendingUndo = activityUndo(dependencies.activity, id, previous) },
            onDeleted = { id -> recordActions.pendingUndo = activityRestoreUndo(dependencies.activity, id) },
            editorHooks = ActivityEditorHooks(
                onOpening = {
                    loadJob?.cancel()
                    repeatMeal.invalidate()
                    mealForm.onOpened(showFavourites = false)
                },
                onLoaded = {
                    glucoseForm.clearPendingSave()
                    recordActions.onEditorOpened(null)
                },
                freshState = { anchor -> freshState(anchor = anchor, isOpen = true, display = display) },
            ),
        ),
    )
    val mealForm: MealFormController = MealFormController(
        store = store,
        environment = MealFormEnvironment(
            entryService = dependencies.mealEntryService,
            favourites = dependencies.favourites,
            suggestMeals = dependencies.suggestMeals,
            quickMeals = dependencies.quickMeals,
            together = SuggestTogetherUseCase(dependencies.mealRepository),
            idGenerator = dependencies.idGenerator,
            logger = dependencies.logger,
            time = dependencies.clock,
            formatter = mealFormatter,
            scope = viewModelScope,
            effectChannel = effectChannel,
            onSaved = recordActions::onSaved,
            ai = dependencies.mealAi,
            photos = dependencies.mealPhotos,
            barcode = dependencies.mealBarcode,
        ),
    )

    fun onOpened() {
        loadJob?.cancel()
        activityForm.editing.cancelLoad()
        repeatMeal.invalidate()
        glucoseForm.clearPendingSave()
        recordActions.onEditorOpened(null)
        store.update { freshState(anchor = time.nowEventTime(), isOpen = true, display = display) }
        insulinForm.onOpened()
        mealForm.onOpened()
    }

    /** Opens the Insulin form for the basal reminder card with the user's scheduled values prefilled. */
    fun onOpenedForBasal(insulinId: String, dose: InsulinUnits) {
        loadJob?.cancel()
        repeatMeal.invalidate()
        glucoseForm.clearPendingSave()
        recordActions.onEditorOpened(null)
        store.update {
            freshState(anchor = time.nowEventTime(), isOpen = true, display = display)
                .copy(selectedTab = ComposerTab.INSULIN)
        }
        mealForm.onOpened(showFavourites = false)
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
        activityForm.editing.cancelLoad()
        repeatMeal.invalidate()
        mealForm.onOpened(showFavourites = false)
        loadJob = viewModelScope.launch {
            val outcome = runCatching {
                glucoseRepository.findActiveById(recordId)?.let(HistoryRecord::Glucose)
                    ?: insulinRepository.findActiveById(recordId)?.let(HistoryRecord::Insulin)
                    ?: mealRepository.findActiveById(recordId)?.let(HistoryRecord::Meal)
            }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) {
                logManualGlucoseFailure(
                    logger = logger,
                    utcEpochMs = clock.nowUtcEpochMs(),
                    eventCode = RECORD_LOAD_FAILED,
                    traceId = TraceId(idGenerator.nextId()),
                    failure = failure,
                )
                return@launch
            }
            outcome.getOrNull()?.let(::openEdit)
        }
    }

    fun onTabSelected(tab: ComposerTab) {
        if (store.current().editingRecordId != null) return
        store.update { it.withTab(tab) }
    }

    /** Returns true when the sheet must stay open, because the discard dialog took over the close. */
    fun onDismissRequested(): Boolean {
        val snapshot = store.current()
        if (snapshot.isBusy()) return true
        val dirty = snapshot.isDirty()
        if (dirty) {
            store.update { it.copy(discardDialogVisible = true, pendingShowOnChart = null, pendingRepeat = false) }
        } else {
            close()
        }
        return dirty
    }

    /**
     * Closes the editor for "Show on chart" and returns the record's stored time and UTC offset;
     * unsaved edits go through the discard dialog first, and null means the editor stays open
     * (UI spec 0004).
     */
    fun onShowOnChart(): EventTime? {
        val snapshot = store.current()
        val allowed = snapshot.editingRecordId != null && !snapshot.isBusy()
        val target = snapshot.time.opening
        return when {
            !allowed -> null
            snapshot.isDirty() -> {
                store.update {
                    it.copy(discardDialogVisible = true, pendingShowOnChart = target, pendingRepeat = false)
                }
                null
            }
            else -> {
                close()
                target
            }
        }
    }

    fun onDiscardConfirmed(): EventTime? {
        val snapshot = store.current()
        return when {
            snapshot.isDeleting -> null
            snapshot.pendingRepeat -> {
                store.update { it.copy(discardDialogVisible = false, pendingRepeat = false) }
                repeatMeal.load(snapshot.editingRecordId)
                null
            }
            else -> {
                close()
                snapshot.pendingShowOnChart
            }
        }
    }

    fun onDiscardDismissed() {
        store.update { it.copy(discardDialogVisible = false, pendingShowOnChart = null, pendingRepeat = false) }
    }

    private fun close() {
        glucoseForm.clearPendingSave()
        store.update { it.closed() }
    }

    private fun openEdit(record: HistoryRecord) {
        glucoseForm.clearPendingSave()
        recordActions.onEditorOpened(record)
        val now = time.nowEventTime()
        val base = freshState(anchor = now, isOpen = true, display = display)
        val glucoseRecord = record as? HistoryRecord.Glucose
        val valueText = glucoseRecord
            ?.let { display.formatter.formatValue(it.reading.value, display.unit) }
            .orEmpty()
        val opening = record.eventTime
        val mealRecord = record as? HistoryRecord.Meal
        val manualMeal = mealRecord?.takeUnless { it.meal.meal.isImported }
        val importedMeal = mealRecord?.takeIf { it.meal.meal.isImported }?.meal?.toImportedMealUi()
        store.update {
            base.copy(
                editingRecordId = record.id,
                selectedTab = when (record) {
                    is HistoryRecord.Insulin -> ComposerTab.INSULIN
                    is HistoryRecord.Glucose -> ComposerTab.GLUCOSE
                    is HistoryRecord.Meal -> ComposerTab.MEAL
                    is HistoryRecord.Activity -> ComposerTab.ACTIVITY
                },
                time = TimeChipState(anchor = now, opening = opening, selected = opening, editing = true),
                glucose = base.glucose.copy(
                    valueText = valueText,
                    openingValueText = valueText,
                    openingValue = glucoseRecord?.reading?.value,
                ),
                meal = manualMeal?.let { mealForm.prefill(it.meal) } ?: base.meal,
                importedMeal = importedMeal,
            )
        }
        if (manualMeal != null) mealForm.observeFavourites()
        if (record is HistoryRecord.Insulin) insulinForm.onOpened(record.record)
    }

    private companion object {
        val RECORD_LOAD_FAILED = LogEventCode("ui.composer_record_load_failed")
    }
}

internal fun ComposerUiState.isBusy(): Boolean =
    glucose.isSaving || insulin.isSaving || meal.isSaving || activity.isSaving || isDeleting

internal fun ComposerUiState.isDirty(): Boolean =
    importedMeal == null && (glucose.valueText != glucose.openingValueText ||
        insulin.differsFromOpening() ||
        meal.differsFromOpening() ||
        activity.differsFromOpening() ||
        time.selected != time.opening)

private fun freshState(
    anchor: EventTime,
    isOpen: Boolean,
    display: ManualGlucoseDisplay,
): ComposerUiState = ComposerUiState(
    isOpen = isOpen,
    editingRecordId = null,
    selectedTab = ComposerTab.MEAL,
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
    meal = MealFormUiState(),
    discardDialogVisible = false,
)

internal class ComposerStateStore(
    initial: ComposerUiState,
    // Runs on every transition to closed, whichever path closed the sheet (Save, Discard, Show on chart, Delete).
    private val onClosed: () -> Unit = {},
) {
    private val mutableState = MutableStateFlow(initial)
    val state: StateFlow<ComposerUiState> = mutableState.asStateFlow()

    fun current(): ComposerUiState = mutableState.value

    fun update(transform: (ComposerUiState) -> ComposerUiState) {
        val wasOpen = mutableState.value.isOpen
        mutableState.update(transform)
        if (wasOpen && !mutableState.value.isOpen) onClosed()
    }
}
