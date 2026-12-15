package com.ddiary.ui.screen.settings

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One mutable source of truth for the site form, persisted in SavedStateHandle across rotation. */
internal class SiteEditStateStore(private val handle: SavedStateHandle) {
    private val restored = restore()
    private val mutable = MutableStateFlow(restored ?: SiteEditUiState())

    var initialized: Boolean = restored != null
    var activeId: String? = restored?.editingId

    val state: StateFlow<SiteEditUiState> = mutable.asStateFlow()

    fun current(): SiteEditUiState = mutable.value

    fun update(transform: (SiteEditUiState) -> SiteEditUiState) {
        val next = transform(mutable.value)
        mutable.value = next
        handle[KEY_STATE] = arrayListOf(
            next.editingId.orEmpty(),
            next.name,
            next.openingName,
            next.nameError?.name.orEmpty(),
            next.saveErrorVisible.toString(),
            next.hideDialogVisible.toString(),
            next.discardDialogVisible.toString(),
        )
    }

    fun showLoading(siteId: String) {
        mutable.value = SiteEditUiState(editingId = siteId, isLoading = true)
    }

    fun markClosed() {
        initialized = false
        activeId = null
        handle.remove<ArrayList<String>>(KEY_STATE)
    }

    private fun restore(): SiteEditUiState? {
        val values = handle.get<ArrayList<String>>(KEY_STATE)?.takeIf { it.size == FIELD_COUNT }
        return values?.let { fields ->
            val it = fields.iterator()
            SiteEditUiState(
                editingId = it.next().ifEmpty { null },
                name = it.next(),
                openingName = it.next(),
                nameError = nameError(it.next()),
                saveErrorVisible = it.next().toBoolean(),
                hideDialogVisible = it.next().toBoolean(),
                discardDialogVisible = it.next().toBoolean(),
            )
        }
    }

    private fun nameError(code: String): SiteEditUiState.NameError? = when (code) {
        SiteEditUiState.NameError.REQUIRED.name -> SiteEditUiState.NameError.REQUIRED
        SiteEditUiState.NameError.TOO_LONG.name -> SiteEditUiState.NameError.TOO_LONG
        SiteEditUiState.NameError.TAKEN.name -> SiteEditUiState.NameError.TAKEN
        else -> null
    }

    private companion object {
        const val KEY_STATE = "site_edit.state"
        const val FIELD_COUNT = 7
    }
}
