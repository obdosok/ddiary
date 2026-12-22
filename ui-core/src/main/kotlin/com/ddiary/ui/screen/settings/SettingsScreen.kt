package com.ddiary.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Settings per UI spec 0005: the list (General: units and language; Insulins: catalog and basal
 * schedule; Other: About), the catalog screen, and the About screen; the hoisted route is owned by
 * each app shell. [SettingsAppInfo.fullSections] is the optional Level A slot rendered before
 * Other on the list.
 */
@Composable
fun settingsScreen(
    state: SettingsUiState,
    actions: SettingsActions,
    route: SettingsRoute.Screen,
    appInfo: SettingsAppInfo,
    contentPadding: PaddingValues,
) {
    when (route) {
        SettingsRoute.LIST -> settingsList(
            state = state,
            actions = actions,
            appInfo = appInfo,
            contentPadding = contentPadding,
        )
        SettingsRoute.ABOUT -> aboutScreen(
            appName = appInfo.about.appName,
            versionText = appInfo.about.versionText,
            contentPadding = contentPadding,
        )
        SettingsRoute.CATALOG -> insulinCatalogScreen(
            state = state.catalog,
            contentPadding = contentPadding,
            onAddClick = { actions.onInsulinEdit(null) },
            onEntryClick = { id -> actions.onInsulinEdit(id) },
        )
        SettingsRoute.SITES -> injectionSitesScreen(
            state = state.sites,
            actions = actions.sites,
            contentPadding = contentPadding,
        )
        else -> Unit
    }
}

@Composable
private fun settingsList(
    state: SettingsUiState,
    actions: SettingsActions,
    appInfo: SettingsAppInfo,
    contentPadding: PaddingValues,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.screenBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.sectionGap),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            if (state.saveError) {
                settingsSaveErrorBanner()
            }
            settingsGroup(heading = stringResource(R.string.settings_section_general)) {
                generalSection(
                    displayUnit = state.displayUnit,
                    onDisplayUnitSelected = actions.onDisplayUnitSelected,
                    language = appInfo.language,
                    onLanguageClick = actions.onLanguageClick,
                )
            }
            insulinsGroup(state = state, actions = actions)
            settingsGroup(heading = stringResource(R.string.sources_title)) {
                dataSourcesSection(
                    state = state.dataSources,
                    actions = actions.dataSources,
                    healthConnect = state.healthConnect,
                    healthConnectActions = actions.healthConnect,
                )
                appInfo.dataSourceRows?.invoke()
                nfcPensSection(state = state.nfcPens, actions = actions.nfcPens)
            }
            settingsGroup(heading = stringResource(R.string.background_section)) {
                backgroundSection(state = state.background, actions = actions.background)
            }
            settingsGroup(heading = stringResource(R.string.settings_ai)) {
                aiSettingsRow(summary = state.ai, onClick = { actions.onRouteChange(SettingsRoute.AI) })
            }
            appInfo.fullSections?.invoke()
            settingsGroup(heading = stringResource(R.string.settings_section_other)) {
                otherSettingsRows(actions.onRouteChange)
            }
        }
    }
}

@Composable
private fun insulinsGroup(state: SettingsUiState, actions: SettingsActions) {
    settingsGroup(heading = stringResource(R.string.settings_section_insulins)) {
        insulinsSection(
            catalogNames = state.visibleInsulinNames,
            siteOptions = state.sites.sites,
            basalSchedule = state.basalSchedule,
            onRouteChange = actions.onRouteChange,
        )
        airShotWindowRow(
            selected = state.nfcPens.airShotWindow,
            onSelected = actions.nfcPens.onAirShotWindowSelected,
        )
    }
}

/** One titled Settings section (UI spec 0005), public so `:ui-full` renders `full` sections with the same style. */
@Composable
fun settingsGroup(
    heading: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Text(
            text = heading,
            style = typography.title,
            color = colors.glucoseValue,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
private fun otherSettingsRows(onRouteChange: (SettingsRoute) -> Unit) {
    settingsLinkRow(R.string.settings_about, onClick = { onRouteChange(SettingsRoute.ABOUT) })
    settingsLinkRow(R.string.settings_error_log, onClick = { onRouteChange(SettingsRoute.ERROR_LOG) })
}

@Composable
private fun settingsLinkRow(@StringRes textRes: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = DdiaryDimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(textRes),
            style = typography.body,
            color = colors.glucoseValue,
        )
    }
}

@Composable
internal fun settingsSaveErrorBanner(modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.validationErrorContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = stringResource(R.string.settings_save_error),
            style = typography.body,
            color = colors.validationErrorOnContainer,
            modifier = Modifier
                .padding(DdiaryDimensions.screenPadding)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
