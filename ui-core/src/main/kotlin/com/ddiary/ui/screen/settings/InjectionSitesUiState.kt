package com.ddiary.ui.screen.settings

import com.ddiary.diary.InjectionSiteOption
import com.ddiary.domain.insulin.InjectionSite

/** Immutable state of the injection sites screen: visible sites, NFC default, error, picker. */
data class InjectionSitesUiState(
    val sites: List<InjectionSiteOption> = emptyList(),
    val defaultSite: InjectionSite? = null,
    val defaultPickerVisible: Boolean = false,
    val saveError: Boolean = false,
)
