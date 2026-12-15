package com.ddiary.ui.screen.settings

import com.ddiary.domain.insulin.InjectionSite

/** Callbacks of the injection sites screen forwarded to its state holder or the app shell. */
data class InjectionSitesActions(
    val onDefaultRowClick: () -> Unit = {},
    val onDefaultSelected: (InjectionSite?) -> Unit = {},
    val onDefaultDismiss: () -> Unit = {},
)
