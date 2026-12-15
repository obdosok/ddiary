package com.ddiary.ui.screen.settings

import androidx.lifecycle.SavedStateHandle
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One mutable source of truth for the insulin form, persisted in SavedStateHandle across rotation. */
internal class InsulinEditStateStore(private val handle: SavedStateHandle) {
    private val restored = restore()
    private val mutable = MutableStateFlow(restored ?: InsulinEditUiState())

    var initialized: Boolean = restored != null
    var activeId: String? = restored?.editingId

    val state: StateFlow<InsulinEditUiState> = mutable.asStateFlow()

    fun current(): InsulinEditUiState = mutable.value

    fun update(transform: (InsulinEditUiState) -> InsulinEditUiState) {
        val next = transform(mutable.value)
        mutable.value = next
        handle[KEY_STATE] = arrayListOf(
            next.editingId.orEmpty(),
            next.name,
            next.category?.name.orEmpty(),
            next.onset,
            next.peak,
            next.duration,
            next.openingName,
            next.openingCategory?.name.orEmpty(),
            next.openingOnset,
            next.openingPeak,
            next.openingDuration,
            next.nameError?.name.orEmpty(),
            next.typeRequired.toString(),
            next.typeLocked.toString(),
            next.saveErrorVisible.toString(),
            next.hideDialogVisible.toString(),
            next.discardDialogVisible.toString(),
        )
    }

    fun showLoading(insulinId: String) {
        mutable.value = InsulinEditUiState(editingId = insulinId, isLoading = true)
    }

    fun markClosed() {
        initialized = false
        activeId = null
        handle.remove<ArrayList<String>>(KEY_STATE)
    }

    private fun restore(): InsulinEditUiState? {
        val values = handle.get<ArrayList<String>>(KEY_STATE)?.takeIf { it.size == FIELD_COUNT }
        return values?.let { fields ->
            val it = fields.iterator()
            InsulinEditUiState(
                editingId = it.next().ifEmpty { null },
                name = it.next(),
                category = category(it.next()),
                onset = it.next(),
                peak = it.next(),
                duration = it.next(),
                openingName = it.next(),
                openingCategory = category(it.next()),
                openingOnset = it.next(),
                openingPeak = it.next(),
                openingDuration = it.next(),
                nameError = nameError(it.next()),
                typeRequired = it.next().toBoolean(),
                typeLocked = it.next().toBoolean(),
                saveErrorVisible = it.next().toBoolean(),
                hideDialogVisible = it.next().toBoolean(),
                discardDialogVisible = it.next().toBoolean(),
            )
        }
    }

    private fun category(code: String): InsulinCategory? = when (code) {
        InsulinCategory.BOLUS.name -> InsulinCategory.BOLUS
        InsulinCategory.BASAL.name -> InsulinCategory.BASAL
        else -> null
    }

    private fun nameError(code: String): InsulinEditUiState.NameError? = when (code) {
        InsulinEditUiState.NameError.REQUIRED.name -> InsulinEditUiState.NameError.REQUIRED
        InsulinEditUiState.NameError.TOO_LONG.name -> InsulinEditUiState.NameError.TOO_LONG
        InsulinEditUiState.NameError.TAKEN.name -> InsulinEditUiState.NameError.TAKEN
        else -> null
    }

    private companion object {
        const val KEY_STATE = "insulin_edit.state"
        const val FIELD_COUNT = 17
    }
}
