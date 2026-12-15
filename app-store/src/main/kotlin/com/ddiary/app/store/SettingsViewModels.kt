package com.ddiary.app.store

import com.ddiary.ui.screen.settings.BasalScheduleViewModel
import com.ddiary.ui.screen.settings.InjectionSitesViewModel
import com.ddiary.ui.screen.settings.InsulinCatalogViewModel
import com.ddiary.ui.screen.settings.InsulinEditViewModel
import com.ddiary.ui.screen.settings.SettingsViewModel

internal data class SettingsViewModels(
    val settings: SettingsViewModel,
    val insulinCatalog: InsulinCatalogViewModel,
    val insulinEdit: InsulinEditViewModel,
    val sites: InjectionSitesViewModel,
    val basalSchedule: BasalScheduleViewModel,
)
