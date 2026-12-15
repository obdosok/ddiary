package com.ddiary.ui.screen.settings

import com.ddiary.domain.glucose.DisplayUnit

/** Callbacks Settings forwards to its state holder or the app shell; no business logic lives here. */
data class SettingsActions(
    val onDisplayUnitSelected: (DisplayUnit) -> Unit,
    val onRouteChange: (SettingsRoute) -> Unit = {},
)
