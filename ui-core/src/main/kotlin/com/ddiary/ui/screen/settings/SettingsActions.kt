package com.ddiary.ui.screen.settings

import com.ddiary.domain.glucose.DisplayUnit

/** Callbacks Settings forwards to its state holder, the platform, or the app shell; no business logic lives here. */
data class SettingsActions(
    val onDisplayUnitSelected: (DisplayUnit) -> Unit,
    val onLanguageClick: () -> Unit = {},
    val onRouteChange: (SettingsRoute) -> Unit = {},
    val onInsulinEdit: (String?) -> Unit = {},
    val sites: InjectionSitesActions = InjectionSitesActions(),
    val dataSources: DataSourcesActions = DataSourcesActions(),
    val healthConnect: HealthConnectSourceActions = HealthConnectSourceActions(),
    val background: BackgroundActions = BackgroundActions(),
    val nfcPens: NfcPensActions = NfcPensActions(),
)
