package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Observes the insulin catalog and groups its visible entries by type (UI spec 0005). */
class InsulinCatalogViewModel(
    observeInsulinCatalog: ObserveInsulinCatalogUseCase,
) : ViewModel() {
    private val mutableState = MutableStateFlow(InsulinCatalogUiState())

    val state: StateFlow<InsulinCatalogUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            observeInsulinCatalog().collect { entries ->
                val visible = entries.filterNot { it.isHidden }
                mutableState.value = InsulinCatalogUiState(
                    bolus = visible.filter { it.category == InsulinCategory.BOLUS },
                    basal = visible.filter { it.category == InsulinCategory.BASAL },
                )
            }
        }
    }
}
