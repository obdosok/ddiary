package com.ddiary.ui.screen.settings

import com.ddiary.domain.glucose.DisplayUnit

/** Callbacks Settings forwards to its state holder or the platform; no business logic lives here. */
data class SettingsActions(
    val onDisplayUnitSelected: (DisplayUnit) -> Unit,
    val onLanguageClick: () -> Unit,
)
