package com.ddiary.ui.screen.settings

import com.ddiary.common.IdGenerator
import com.ddiary.common.TraceId
import com.ddiary.diary.AddCustomInsulinUseCase
import com.ddiary.diary.CustomInsulinResult
import com.ddiary.diary.CustomInsulinTimings
import com.ddiary.diary.EditCustomInsulinUseCase
import com.ddiary.diary.HideCustomInsulinUseCase
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

internal data class CustomInsulinUseCases(
    val add: AddCustomInsulinUseCase,
    val edit: EditCustomInsulinUseCase,
    val hide: HideCustomInsulinUseCase,
)

/** Runs the custom-insulin add/edit/hide use cases and maps their results to form state. */
internal class InsulinEditWriter(
    private val useCases: CustomInsulinUseCases,
    private val idGenerator: IdGenerator,
    private val store: InsulinEditStateStore,
    private val scope: CoroutineScope,
    private val effects: Channel<InsulinEditViewModel.Effect>,
    private val onReturnedToCatalog: () -> Unit = {},
) {
    fun save(snapshot: InsulinEditUiState) {
        val traceId = TraceId(idGenerator.nextId())
        val timings = CustomInsulinTimings(snapshot.onset, snapshot.peak, snapshot.duration)
        scope.launch {
            val outcome = runCatching {
                if (snapshot.editingId == null) {
                    useCases.add(snapshot.name, snapshot.category, timings, traceId)
                } else {
                    useCases.edit(snapshot.editingId, snapshot.name, snapshot.category, timings, traceId)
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
            if (failure == null && outcome.getOrThrow() is CustomInsulinResult.Hidden) {
                returnToCatalog()
            } else {
                store.update { it.copy(isSaving = false, saveErrorVisible = true) }
            }
        }
    }

    fun returnToCatalog() {
        store.update {
            it.copy(
                isLoading = false,
                isSaving = false,
                hideDialogVisible = false,
                discardDialogVisible = false,
            )
        }
        store.markClosed()
        effects.trySend(InsulinEditViewModel.Effect.ReturnToCatalog)
        onReturnedToCatalog()
    }

    private fun handleSaveResult(result: CustomInsulinResult) {
        when (result) {
            is CustomInsulinResult.Saved -> returnToCatalog()
            CustomInsulinResult.NameRequired ->
                store.update { it.copy(isSaving = false, nameError = InsulinEditUiState.NameError.REQUIRED) }
            CustomInsulinResult.NameTooLong ->
                store.update { it.copy(isSaving = false, nameError = InsulinEditUiState.NameError.TOO_LONG) }
            CustomInsulinResult.NameTaken ->
                store.update { it.copy(isSaving = false, nameError = InsulinEditUiState.NameError.TAKEN) }
            CustomInsulinResult.CategoryRequired -> store.update { it.copy(isSaving = false, typeRequired = true) }
            CustomInsulinResult.TypeLocked ->
                store.update { it.copy(isSaving = false, typeLocked = true, category = it.openingCategory) }
            CustomInsulinResult.NotCustom, is CustomInsulinResult.Hidden ->
                store.update { it.copy(isSaving = false, saveErrorVisible = true) }
        }
    }
}
