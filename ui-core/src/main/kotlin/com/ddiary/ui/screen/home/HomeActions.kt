package com.ddiary.ui.screen.home

import com.ddiary.domain.insulin.InsulinUnits

/** Callbacks Home forwards to its state holder or the shell; no business logic lives here. */
data class HomeActions(
    val onRetryLoad: () -> Unit,
    val onBasalAddClick: (String, InsulinUnits) -> Unit = { _, _ -> },
    val onRefresh: (() -> Unit)? = null,
    val onOpenSources: (() -> Unit)? = null,
    val onRecordClick: (String) -> Unit = {},
    val backgroundSetup: BackgroundSetupCard? = null,
)
