package com.ddiary.ui.screen.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.IdGenerator
import com.ddiary.diary.AddCustomSiteUseCase
import com.ddiary.diary.HideCustomSiteUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.RenameCustomSiteUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * State holder of the injection site add/rename form: field, inline validation, Hide, the discard
 * dialog, and SavedStateHandle persistence across rotation (UI spec 0005; D130).
 */
class SiteEditViewModel(
    addCustomSite: AddCustomSiteUseCase,
    renameCustomSite: RenameCustomSiteUseCase,
    hideCustomSite: HideCustomSiteUseCase,
    private val observeInjectionSites: ObserveInjectionSitesUseCase,
    idGenerator: IdGenerator,
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val store = SiteEditStateStore(savedStateHandle)
    private val effectChannel = Channel<Effect>(Channel.BUFFERED)
    private var loadJob: Job? = null
    private val writer = SiteEditWriter(
        useCases = CustomSiteUseCases(
            add = addCustomSite,
            rename = renameCustomSite,
            hide = hideCustomSite,
        ),
        idGenerator = idGenerator,
        store = store,
        scope = viewModelScope,
        effects = effectChannel,
        onReturnedToSites = { loadJob?.cancel() },
    )

    val state: StateFlow<SiteEditUiState> = store.state
    val effects: Flow<Effect> = effectChannel.receiveAsFlow()

    fun onOpened(siteId: String?) {
        if (store.initialized && store.activeId == siteId) return
        loadJob?.cancel()
        store.initialized = true
        store.activeId = siteId
        if (siteId == null) {
            store.update { SiteEditUiState() }
            return
        }
        store.showLoading(siteId)
        loadJob = viewModelScope.launch {
            val option = observeInjectionSites().first().firstOrNull { candidate ->
                !candidate.isBuiltIn && !candidate.isHidden && candidate.site.value == siteId
            }
            val name = option?.name
            if (name == null) {
                writer.returnToSites()
                return@launch
            }
            store.update {
                SiteEditUiState(editingId = siteId, name = name, openingName = name)
            }
        }
    }

    fun onNameChanged(value: String) {
        if (store.current().isLoading) return
        store.update { it.copy(name = value, nameError = null, saveErrorVisible = false) }
    }

    fun onSaveClicked() {
        val snapshot = store.current()
        if (snapshot.isLoading || snapshot.isSaving) return
        store.update {
            it.copy(isSaving = true, saveErrorVisible = false, nameError = null)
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
            writer.returnToSites()
        } else if (snapshot.isDirty) {
            store.update { it.copy(discardDialogVisible = true) }
        } else {
            writer.returnToSites()
        }
    }

    fun onDiscardAnswered(confirm: Boolean) {
        if (store.current().isLoading) return
        store.update { it.copy(discardDialogVisible = false) }
        if (confirm) writer.returnToSites()
    }

    enum class HideAction { OPEN, CANCEL, CONFIRM }

    /** One-shot outcomes of the site form; navigation stays in the app shell. */
    sealed interface Effect {
        data object ReturnToSites : Effect
    }
}
