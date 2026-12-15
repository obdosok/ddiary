package com.ddiary.app.store

import com.ddiary.ui.screen.settings.BasalScheduleViewModel
import com.ddiary.ui.screen.settings.InsulinCatalogViewModel
import com.ddiary.ui.screen.settings.InsulinEditViewModel
import com.ddiary.ui.screen.settings.SettingsViewModel

internal data class SettingsViewModels(
    val settings: SettingsViewModel,
    val insulinCatalog: InsulinCatalogViewModel,
    val insulinEdit: InsulinEditViewModel,
    val basalSchedule: BasalScheduleViewModel,
)
