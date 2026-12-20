package com.ddiary.app.full

import com.ddiary.ui.full.settings.TargetRangeViewModel
import com.ddiary.ui.screen.settings.AiSettingsViewModel
import com.ddiary.ui.screen.settings.BackgroundSettingsViewModel
import com.ddiary.ui.screen.settings.BasalScheduleViewModel
import com.ddiary.ui.screen.settings.DataSourcesViewModel
import com.ddiary.ui.screen.settings.ErrorLogViewModel
import com.ddiary.ui.screen.settings.InjectionSitesActions
import com.ddiary.ui.screen.settings.InjectionSitesViewModel
import com.ddiary.ui.screen.settings.SettingsRoute
import com.ddiary.ui.screen.settings.InsulinCatalogViewModel
import com.ddiary.ui.screen.settings.InsulinEditViewModel
import com.ddiary.ui.screen.settings.NfcPensViewModel
import com.ddiary.ui.screen.settings.SettingsViewModel
import com.ddiary.ui.screen.settings.SiteEditViewModel

internal data class SettingsViewModels(
    val settings: SettingsViewModel,
    val insulinCatalog: InsulinCatalogViewModel,
    val insulinEdit: InsulinEditViewModel,
    val sites: InjectionSitesViewModel,
    val siteEdit: SiteEditViewModel,
    val basalSchedule: BasalScheduleViewModel,
    val dataSources: DataSourcesViewModel,
    val targetRange: TargetRangeViewModel,
    val aiSettings: AiSettingsViewModel,
    val background: BackgroundSettingsViewModel,
    val errorLog: ErrorLogViewModel,
    val nfcPens: NfcPensViewModel,
    val alerts: AlertSettingsHost,
    val healthConnect: HealthConnectSourceBinding = HealthConnectSourceBinding(),
)

internal fun injectionSitesActions(
    sites: InjectionSitesViewModel,
    onRouteChange: (SettingsRoute) -> Unit,
) = InjectionSitesActions(
    onAddClick = { onRouteChange(SettingsRoute.SiteEdit(null)) },
    onSiteClick = { id -> onRouteChange(SettingsRoute.SiteEdit(id)) },
    onDefaultRowClick = sites::onDefaultRowClick,
    onDefaultSelected = sites::onDefaultSelected,
    onDefaultDismiss = sites::onDefaultPickerDismissed,
)
