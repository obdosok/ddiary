package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.IdGenerator
import com.ddiary.common.TraceId
import com.ddiary.diary.DefaultInjectionSiteResult
import com.ddiary.diary.ObserveDefaultInjectionSiteUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.SetDefaultInjectionSiteUseCase
import com.ddiary.domain.insulin.InjectionSite
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State holder of the injection sites screen: visible sites and the NFC default site (UI spec 0005). */
class InjectionSitesViewModel(
    observeInjectionSites: ObserveInjectionSitesUseCase,
    observeDefaultInjectionSite: ObserveDefaultInjectionSiteUseCase,
    private val setDefaultInjectionSite: SetDefaultInjectionSiteUseCase,
    private val idGenerator: IdGenerator,
) : ViewModel() {
    private val mutableState = MutableStateFlow(InjectionSitesUiState())

    val state: StateFlow<InjectionSitesUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            observeInjectionSites().collect { sites ->
                mutableState.update { it.copy(sites = sites) }
            }
        }
        viewModelScope.launch {
            observeDefaultInjectionSite().collect { site ->
                mutableState.update { it.copy(defaultSite = site) }
            }
        }
    }

    fun onDefaultRowClick() {
        mutableState.update { it.copy(defaultPickerVisible = true) }
    }

    fun onDefaultPickerDismissed() {
        mutableState.update { it.copy(defaultPickerVisible = false) }
    }

    fun onDefaultSelected(site: InjectionSite?) {
        mutableState.update { it.copy(defaultPickerVisible = false) }
        val traceId = TraceId(idGenerator.nextId())
        viewModelScope.launch {
            val outcome = runCatching { setDefaultInjectionSite(site, traceId) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            val saved = failure == null && outcome.getOrThrow() is DefaultInjectionSiteResult.Saved
            mutableState.update { it.copy(saveError = !saved) }
        }
    }
}
