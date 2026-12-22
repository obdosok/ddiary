package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** The screen of one start-screen section (UI spec 0005, "Settings start screen"); the rows are the existing ones. */
@Composable
internal fun settingsSectionScreen(
    route: SettingsRoute.Screen,
    state: SettingsUiState,
    actions: SettingsActions,
    appInfo: SettingsAppInfo,
    contentPadding: PaddingValues,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(modifier = Modifier.fillMaxSize(), color = colors.screenBackground) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.sectionGap),
        ) {
            Text(
                text = stringResource(sectionTitle(route)),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            if (state.saveError) settingsSaveErrorBanner()
            when (route) {
                SettingsRoute.INSULINS -> insulinsContent(state, actions)
                SettingsRoute.RANGE_ALERTS -> appInfo.rangeAlerts?.content?.invoke()
                SettingsRoute.DATA_SOURCES -> dataSourcesContent(state, actions, appInfo)
                SettingsRoute.BACKGROUND -> settingsCard {
                    backgroundSection(state = state.background, actions = actions.background)
                }
                SettingsRoute.DISPLAY -> settingsCard {
                    generalSection(
                        displayUnit = state.displayUnit,
                        onDisplayUnitSelected = actions.onDisplayUnitSelected,
                        language = appInfo.language,
                        onLanguageClick = actions.onLanguageClick,
                    )
                }
                SettingsRoute.FOOD_AI -> settingsCard {
                    aiSettingsRow(state.ai, onClick = { actions.onRouteChange(SettingsRoute.AI) })
                    settingsRowDivider(inset = 0.dp)
                    appInfo.foodAiRows?.invoke()
                }
                SettingsRoute.APP -> settingsCard { otherSettingsRows(actions.onRouteChange) }
                else -> Unit
            }
        }
    }
}

private fun sectionTitle(route: SettingsRoute.Screen): Int = when (route) {
    SettingsRoute.INSULINS -> startRowTitle(SettingsStartRowId.INSULINS)
    SettingsRoute.RANGE_ALERTS -> startRowTitle(SettingsStartRowId.RANGE_ALERTS)
    SettingsRoute.DATA_SOURCES -> startRowTitle(SettingsStartRowId.DATA_SOURCES)
    SettingsRoute.BACKGROUND -> startRowTitle(SettingsStartRowId.BACKGROUND)
    SettingsRoute.DISPLAY -> startRowTitle(SettingsStartRowId.DISPLAY)
    SettingsRoute.FOOD_AI -> startRowTitle(SettingsStartRowId.FOOD_AI)
    else -> R.string.settings_group_app
}

@Composable
private fun insulinsContent(state: SettingsUiState, actions: SettingsActions) {
    settingsCard {
        insulinsSection(
            catalogNames = state.visibleInsulinNames,
            siteOptions = state.sites.sites,
            basalSchedule = state.basalSchedule,
            onRouteChange = actions.onRouteChange,
        )
    }
    settingsGroup(heading = stringResource(R.string.settings_group_pen)) {
        nfcPensSection(state = state.nfcPens, actions = actions.nfcPens)
        airShotWindowRow(
            selected = state.nfcPens.airShotWindow,
            onSelected = actions.nfcPens.onAirShotWindowSelected,
        )
    }
}

@Composable
private fun dataSourcesContent(state: SettingsUiState, actions: SettingsActions, appInfo: SettingsAppInfo) {
    settingsGroup(heading = stringResource(R.string.settings_group_glucose)) {
        appInfo.dataSourceRows?.invoke()
        companionRow(state = state.dataSources, actions = actions.dataSources)
        laterSourcesRow()
        appInfo.calibrationRows?.invoke()
    }
    settingsGroup(heading = stringResource(R.string.settings_group_activity)) {
        healthConnectSourceRow(state = state.healthConnect, actions = actions.healthConnect)
    }
}
