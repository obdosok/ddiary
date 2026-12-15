package com.ddiary.ui.screen.composer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.domain.EventTime
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/**
 * State holder of the composer sheet: frame, tab, time chip, dirty state, and the Insulin and
 * Glucose forms (docs/specs/ui/0013-home-and-app-shell.md, docs/specs/ui/0001-manual-glucose.md,
 * docs/specs/ui/0002-manual-insulin-logging.md).
 */
class ComposerViewModel(
    dependencies: ComposerDependencies,
    private val time: ManualGlucoseTime,
    private val display: ManualGlucoseDisplay,
    insulinFormatter: InsulinDoseFormatter,
) : ViewModel() {
    private val effectChannel = Channel<ComposerUiEffect>(Channel.BUFFERED)
    private val store = ComposerStateStore(freshState(anchor = time.nowEventTime(), isOpen = false))

    val state: StateFlow<ComposerUiState> = store.state
    val effects: Flow<ComposerUiEffect> = effectChannel.receiveAsFlow()
    val timeChip = TimeChipController(store = store, time = time)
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
        ),
    )
    val insulinForm = InsulinFormController(
        store = store,
        environment = InsulinFormEnvironment(
            entryService = dependencies.insulinEntryService,
            observeCatalog = dependencies.observeInsulinCatalog,
            idGenerator = dependencies.idGenerator,
            logger = dependencies.logger,
            time = dependencies.clock,
            formatter = insulinFormatter,
            scope = viewModelScope,
            effectChannel = effectChannel,
        ),
    )

    fun onOpened() {
        glucoseForm.clearPendingSave()
        store.update { freshState(anchor = time.nowEventTime(), isOpen = true) }
        insulinForm.onOpened()
    }

    fun onTabSelected(tab: ComposerTab) {
        store.update { it.copy(selectedTab = tab) }
    }

    /** Returns true when the sheet must stay open, because the discard dialog took over the close. */
    fun onDismissRequested(): Boolean {
        val snapshot = store.current()
        if (snapshot.glucose.isSaving || snapshot.insulin.isSaving) return true
        val dirty = snapshot.glucose.valueText.isNotEmpty() ||
            snapshot.insulin.doseText.isNotEmpty() ||
            snapshot.insulin.site != null ||
            snapshot.insulin.side != null ||
            snapshot.time.selected != snapshot.time.anchor
        if (dirty) {
            store.update { it.copy(discardDialogVisible = true) }
        } else {
            close()
        }
        return dirty
    }

    fun onDiscardConfirmed() {
        close()
    }

    fun onDiscardDismissed() {
        store.update { it.copy(discardDialogVisible = false) }
    }

    private fun close() {
        glucoseForm.clearPendingSave()
        store.update { it.copy(isOpen = false, discardDialogVisible = false) }
    }

    private fun freshState(anchor: EventTime, isOpen: Boolean): ComposerUiState = ComposerUiState(
        isOpen = isOpen,
        selectedTab = ComposerTab.INSULIN,
        time = TimeChipState(
            anchor = anchor,
            selected = anchor,
            changed = false,
            futureClamped = false,
            pendingDate = null,
            datePickerVisible = false,
            timePickerVisible = false,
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
}

internal class ComposerStateStore(initial: ComposerUiState) {
    private val mutableState = MutableStateFlow(initial)
    val state: StateFlow<ComposerUiState> = mutableState.asStateFlow()

    fun current(): ComposerUiState = mutableState.value

    fun update(transform: (ComposerUiState) -> ComposerUiState) {
        mutableState.update(transform)
    }
}
