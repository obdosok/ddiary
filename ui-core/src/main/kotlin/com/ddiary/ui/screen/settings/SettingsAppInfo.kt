package com.ddiary.ui.screen.settings

import androidx.compose.runtime.Composable

/**
 * App-supplied Settings values and slots: the current app language, the About screen content, and
 * the optional `full` sections rendered before the Other group and the optional extra rows
 * rendered after the Data sources rows when non-null
 * (docs/specs/0006-ui-core.md; UI spec 0014 section 2). [rangeAlerts], [forecastModel] and [extraSourceNames]
 * feed the start screen of groups (UI spec 0005).
 */
data class SettingsAppInfo(
    val language: SettingsLanguage?,
    val about: SettingsAbout,
    val fullSections: (@Composable () -> Unit)? = null,
    val dataSourceRows: (@Composable () -> Unit)? = null,
    val rangeAlerts: SettingsRangeAlerts? = null,
    val forecastModel: SettingsLinkEntry? = null,
    val extraSourceNames: List<String> = emptyList(),
)
