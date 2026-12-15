package com.ddiary.ui.screen.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.IdGenerator
import com.ddiary.diary.AddCustomInsulinUseCase
import com.ddiary.diary.EditCustomInsulinUseCase
import com.ddiary.diary.HideCustomInsulinUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * State holder of the insulin add/edit form: fields, inline validation, TypeLocked, Hide, the
 * discard dialog, and SavedStateHandle persistence across rotation (UI spec 0005; D130).
 */
class InsulinEditViewModel(
    addCustomInsulin: AddCustomInsulinUseCase,
    editCustomInsulin: EditCustomInsulinUseCase,
    hideCustomInsulin: HideCustomInsulinUseCase,
    private val observeInsulinCatalog: ObserveInsulinCatalogUseCase,
    idGenerator: IdGenerator,
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val store = InsulinEditStateStore(savedStateHandle)
    private val effectChannel = Channel<Effect>(Channel.BUFFERED)
    private var loadJob: Job? = null
    private val writer = InsulinEditWriter(
        useCases = CustomInsulinUseCases(add = addCustomInsulin, edit = editCustomInsulin, hide = hideCustomInsulin),
        idGenerator = idGenerator,
        store = store,
        scope = viewModelScope,
        effects = effectChannel,
        onReturnedToCatalog = { loadJob?.cancel() },
    )

    val state: StateFlow<InsulinEditUiState> = store.state
    val effects: Flow<Effect> = effectChannel.receiveAsFlow()

    fun onOpened(insulinId: String?) {
        if (store.initialized && store.activeId == insulinId) return
        loadJob?.cancel()
        store.initialized = true
        store.activeId = insulinId
        if (insulinId == null) {
            store.update { InsulinEditUiState() }
            return
        }
        store.showLoading(insulinId)
        loadJob = viewModelScope.launch {
            val entry = observeInsulinCatalog().first().firstOrNull { it.id == insulinId && !it.isBuiltIn }
            if (entry == null) {
                writer.returnToCatalog()
                return@launch
            }
            val onset = entry.onset.orEmpty()
            val peak = entry.peak.orEmpty()
            val duration = entry.totalDuration.orEmpty()
            store.update {
                InsulinEditUiState(
                    editingId = entry.id,
                    name = entry.name,
                    category = entry.category,
                    onset = onset,
                    peak = peak,
                    duration = duration,
                    openingName = entry.name,
                    openingCategory = entry.category,
                    openingOnset = onset,
                    openingPeak = peak,
                    openingDuration = duration,
                )
            }
        }
    }

    fun onNameChanged(value: String) {
        if (store.current().isLoading) return
        store.update { it.copy(name = value, nameError = null, saveErrorVisible = false) }
    }

    fun onCategorySelected(category: InsulinCategory) {
        if (store.current().isLoading) return
        store.update {
            it.copy(category = category, typeRequired = false, typeLocked = false, saveErrorVisible = false)
        }
    }

    fun onOnsetChanged(value: String) {
        if (store.current().isLoading) return
        store.update { it.copy(onset = value, saveErrorVisible = false) }
    }

    fun onPeakChanged(value: String) {
        if (store.current().isLoading) return
        store.update { it.copy(peak = value, saveErrorVisible = false) }
    }

    fun onDurationChanged(value: String) {
        if (store.current().isLoading) return
        store.update { it.copy(duration = value, saveErrorVisible = false) }
    }

    fun onSaveClicked() {
        val snapshot = store.current()
        if (snapshot.isLoading || snapshot.isSaving) return
        store.update {
            it.copy(
                isSaving = true,
                saveErrorVisible = false,
                nameError = null,
                typeRequired = false,
                typeLocked = false,
            )
        }
        writer.save(snapshot)
    }

    fun onHideAction(action: HideAction) {
        val snapshot = store.current()
        if (snapshot.isLoading) return
        when (action) {
            HideAction.OPEN -> if (snapshot.isEditing && !snapshot.isSaving) {
                store.update { it.copy(hideDialogVisible = true) }
            }
            HideAction.CANCEL -> store.update { it.copy(hideDialogVisible = false) }
            HideAction.CONFIRM -> {
                val id = snapshot.editingId
                if (!snapshot.isSaving && id != null) {
                    store.update { it.copy(hideDialogVisible = false, isSaving = true, saveErrorVisible = false) }
                    writer.hide(id)
                }
            }
        }
    }

    fun onBackRequested() {
        val snapshot = store.current()
        if (snapshot.isSaving) return
        if (snapshot.isLoading) {
            writer.returnToCatalog()
        } else if (snapshot.isDirty) {
            store.update { it.copy(discardDialogVisible = true) }
        } else {
            writer.returnToCatalog()
        }
    }

    fun onDiscardAnswered(confirm: Boolean) {
        if (store.current().isLoading) return
        store.update { it.copy(discardDialogVisible = false) }
        if (confirm) writer.returnToCatalog()
    }

    enum class HideAction { OPEN, CANCEL, CONFIRM }

    /** One-shot outcomes of the insulin form; navigation stays in the app shell. */
    sealed interface Effect {
        data object ReturnToCatalog : Effect
    }
}
