package com.ddiary.ui.screen.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val IconTileSize = 38.dp
private val IconTileShape = RoundedCornerShape(10.dp)
private val IconSize = 22.dp

/** The Settings start screen (UI spec 0005): the notification warning, then three groups of rows. */
@Composable
internal fun settingsStartScreen(
    state: SettingsUiState,
    actions: SettingsActions,
    appInfo: SettingsAppInfo,
    contentPadding: PaddingValues,
    scrollState: ScrollState,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val warning = settingsWarning(state.background, alertsOn = appInfo.rangeAlerts?.alertsOn == true)
    Surface(modifier = Modifier.fillMaxSize(), color = colors.screenBackground) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(scrollState)
                .padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.sectionGap),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            warning?.let { settingsWarningCard(it, onTurnOn = actions.background.onAllowNotifications) }
            settingsStartGroups(appInfo.rangeAlerts != null, appInfo.forecastModel != null).forEach { (group, rows) ->
                settingsGroup(heading = stringResource(group.headingRes)) {
                    rows.forEachIndexed { index, id ->
                        if (index > 0) settingsRowDivider()
                        startRow(id, state, actions, appInfo)
                    }
                }
            }
        }
    }
}

@Composable
private fun startRow(
    id: SettingsStartRowId,
    state: SettingsUiState,
    actions: SettingsActions,
    appInfo: SettingsAppInfo,
) {
    val onClick = startRowClick(id, actions, appInfo)
    startRowContent(
        iconRes = startRowIcon(id),
        titleRes = startRowTitle(id),
        summary = startRowSummary(id, state, appInfo),
        onClick = onClick,
    )
}

private fun startRowClick(id: SettingsStartRowId, actions: SettingsActions, appInfo: SettingsAppInfo): () -> Unit {
    val open = actions.onRouteChange
    return when (id) {
        SettingsStartRowId.INSULINS -> { { open(SettingsRoute.INSULINS) } }
        SettingsStartRowId.RANGE_ALERTS -> { { open(SettingsRoute.RANGE_ALERTS) } }
        SettingsStartRowId.FORECAST_MODEL -> appInfo.forecastModel?.onClick ?: {}
        SettingsStartRowId.FOOD_AI -> {
            { open(if (appInfo.foodAiRows != null) SettingsRoute.FOOD_AI else SettingsRoute.AI) }
        }
        SettingsStartRowId.DATA_SOURCES -> { { open(SettingsRoute.DATA_SOURCES) } }
        SettingsStartRowId.BACKGROUND -> { { open(SettingsRoute.BACKGROUND) } }
        SettingsStartRowId.DISPLAY -> { { open(SettingsRoute.DISPLAY) } }
        SettingsStartRowId.ABOUT -> { { open(SettingsRoute.APP) } }
    }
}

@DrawableRes
private fun startRowIcon(id: SettingsStartRowId): Int = when (id) {
    SettingsStartRowId.INSULINS -> R.drawable.ic_settings_insulins
    SettingsStartRowId.RANGE_ALERTS -> R.drawable.ic_settings_range_alerts
    SettingsStartRowId.FORECAST_MODEL -> R.drawable.ic_settings_forecast
    SettingsStartRowId.FOOD_AI -> R.drawable.ic_settings_food_ai
    SettingsStartRowId.DATA_SOURCES -> R.drawable.ic_settings_data
    SettingsStartRowId.BACKGROUND -> R.drawable.ic_settings_background
    SettingsStartRowId.DISPLAY -> R.drawable.ic_settings_display
    SettingsStartRowId.ABOUT -> R.drawable.ic_settings_about
}

@StringRes
internal fun startRowTitle(id: SettingsStartRowId): Int = when (id) {
    SettingsStartRowId.INSULINS -> R.string.settings_section_insulins
    SettingsStartRowId.RANGE_ALERTS -> R.string.settings_range_alerts
    SettingsStartRowId.FORECAST_MODEL -> R.string.settings_forecast_model
    SettingsStartRowId.FOOD_AI -> R.string.settings_food_ai
    SettingsStartRowId.DATA_SOURCES -> R.string.sources_title
    SettingsStartRowId.BACKGROUND -> R.string.settings_background
    SettingsStartRowId.DISPLAY -> R.string.settings_display
    SettingsStartRowId.ABOUT -> R.string.settings_about
}

@Composable
private fun startRowContent(@DrawableRes iconRes: Int, @StringRes titleRes: Int, summary: String, onClick: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.listRowMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = DdiaryDimensions.space3, vertical = DdiaryDimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(IconTileSize)
                .background(MaterialTheme.colorScheme.primaryContainer, IconTileShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(IconSize),
            )
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = DdiaryDimensions.space3)) {
            Text(text = stringResource(titleRes), style = typography.body, color = colors.glucoseValue)
            if (summary.isNotEmpty()) {
                Text(text = summary, style = typography.meta, color = colors.glucoseUnit)
            }
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.glucoseUnit,
            modifier = Modifier.size(IconSize),
        )
    }
}

@Composable
internal fun settingsRowDivider(inset: Dp = IconTileSize + DdiaryDimensions.space3 * 2) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = inset)
            .height(1.dp)
            .background(colors.divider),
    )
}

@Composable
private fun settingsWarningCard(warning: SettingsWarning, onTurnOn: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(DdiaryDimensions.space3),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            Text(text = stringResource(warning.textRes), style = typography.body, color = colors.warning)
            OutlinedButton(onClick = onTurnOn, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
                Text(text = stringResource(R.string.settings_warning_action), style = typography.label)
            }
        }
    }
}
