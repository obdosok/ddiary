package com.ddiary.ui.screen.settings

import com.ddiary.common.IdGenerator
import com.ddiary.common.TraceId
import com.ddiary.diary.AddCustomSiteUseCase
import com.ddiary.diary.CustomSiteResult
import com.ddiary.diary.HideCustomSiteUseCase
import com.ddiary.diary.RenameCustomSiteUseCase
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

internal data class CustomSiteUseCases(
    val add: AddCustomSiteUseCase,
    val rename: RenameCustomSiteUseCase,
    val hide: HideCustomSiteUseCase,
)

/** Runs the custom-site add/rename/hide use cases and maps their results to form state. */
internal class SiteEditWriter(
    private val useCases: CustomSiteUseCases,
    private val idGenerator: IdGenerator,
    private val store: SiteEditStateStore,
    private val scope: CoroutineScope,
    private val effects: Channel<SiteEditViewModel.Effect>,
    private val onReturnedToSites: () -> Unit = {},
) {
    fun save(snapshot: SiteEditUiState) {
        val traceId = TraceId(idGenerator.nextId())
        scope.launch {
            val outcome = runCatching {
                val id = snapshot.editingId
                if (id == null) {
                    useCases.add(snapshot.name, traceId)
                } else {
                    useCases.rename(id, snapshot.name, traceId)
                }
            }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) {
                store.update { it.copy(isSaving = false, saveErrorVisible = true) }
            } else {
                handleSaveResult(outcome.getOrThrow())
            }
        }
    }

    fun hide(id: String) {
        val traceId = TraceId(idGenerator.nextId())
        scope.launch {
            val outcome = runCatching { useCases.hide(id, traceId) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure == null && outcome.getOrThrow() is CustomSiteResult.Hidden) {
                returnToSites()
            } else {
                store.update { it.copy(isSaving = false, saveErrorVisible = true) }
            }
        }
    }

    fun returnToSites() {
        store.update {
            it.copy(
                isLoading = false,
                isSaving = false,
                hideDialogVisible = false,
                discardDialogVisible = false,
            )
        }
        store.markClosed()
        effects.trySend(SiteEditViewModel.Effect.ReturnToSites)
        onReturnedToSites()
    }

    private fun handleSaveResult(result: CustomSiteResult) {
        when (result) {
            is CustomSiteResult.Saved -> returnToSites()
            CustomSiteResult.NameRequired ->
                store.update { it.copy(isSaving = false, nameError = SiteEditUiState.NameError.REQUIRED) }
            CustomSiteResult.NameTooLong ->
                store.update { it.copy(isSaving = false, nameError = SiteEditUiState.NameError.TOO_LONG) }
            CustomSiteResult.NameTaken ->
                store.update { it.copy(isSaving = false, nameError = SiteEditUiState.NameError.TAKEN) }
            CustomSiteResult.NotCustom, is CustomSiteResult.Hidden ->
                store.update { it.copy(isSaving = false, saveErrorVisible = true) }
        }
    }
}
