package com.ddiary.ui.screen.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

private enum class SettingsSubRoute { List, About }

/**
 * Owns the Settings sub-route: the list or About, so back from About returns to the list
 * (UI spec 0005 section 5). Later PRs add the catalog and schedule sub-screens here.
 */
@Composable
fun settingsHost(
    state: SettingsUiState,
    actions: SettingsActions,
    language: SettingsLanguage?,
    about: SettingsAbout,
    contentPadding: PaddingValues,
) {
    var route by rememberSaveable { mutableStateOf(SettingsSubRoute.List) }
    BackHandler(enabled = route == SettingsSubRoute.About) {
        route = SettingsSubRoute.List
    }
    when (route) {
        SettingsSubRoute.List -> settingsScreen(
            state = state,
            actions = actions,
            language = language,
            onAboutClick = { route = SettingsSubRoute.About },
            contentPadding = contentPadding,
        )
        SettingsSubRoute.About -> aboutScreen(
            appName = about.appName,
            versionText = about.versionText,
            contentPadding = contentPadding,
        )
    }
}
