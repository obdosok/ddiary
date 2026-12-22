package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.screen.home.ageBetweenUtcMs
import com.ddiary.ui.screen.home.ageText
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** The Health Connect row below the local companion row (UI spec 0018); hidden until the first check. */
@Composable
fun healthConnectSourceRow(
    state: HealthConnectSourceUiState,
    actions: HealthConnectSourceActions,
    modifier: Modifier = Modifier,
) {
    if (state.row == HealthConnectRowState.Checking) return
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .padding(vertical = DdiaryDimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = DdiaryDimensions.space2)) {
            Text(
                text = stringResource(R.string.source_health_connect_title),
                style = typography.body,
                color = colors.glucoseValue,
            )
            Text(text = statusLine(state), style = typography.meta, color = colors.glucoseUnit)
            if (state.row is HealthConnectRowState.Failed) {
                Text(
                    text = stringResource(R.string.source_health_connect_failed),
                    style = typography.meta,
                    color = colors.glucoseUnit,
                )
            }
        }
        rowAction(state = state, actions = actions)
    }
}

@Composable
private fun rowAction(state: HealthConnectSourceUiState, actions: HealthConnectSourceActions) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val buttonModifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
    when (val row = state.row) {
        HealthConnectRowState.Checking -> Unit
        HealthConnectRowState.NotInstalled -> OutlinedButton(onClick = actions.onInstall, modifier = buttonModifier) {
            Text(text = stringResource(R.string.source_health_connect_install), style = typography.label)
        }
        HealthConnectRowState.NeedsUpdate -> OutlinedButton(onClick = actions.onInstall, modifier = buttonModifier) {
            Text(text = stringResource(R.string.source_health_connect_update_action), style = typography.label)
        }
        is HealthConnectRowState.AccessNeeded -> Row(verticalAlignment = Alignment.CenterVertically) {
            if (row.canRefresh) {
                refreshButton(state, actions, buttonModifier)
                Spacer(modifier = Modifier.width(DdiaryDimensions.space2))
            }
            accessButton(row, actions, buttonModifier)
        }
        is HealthConnectRowState.Connected, is HealthConnectRowState.Failed ->
            refreshButton(state, actions, buttonModifier)
    }
}

@Composable
private fun accessButton(
    row: HealthConnectRowState.AccessNeeded,
    actions: HealthConnectSourceActions,
    modifier: Modifier,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    if (row.refused) {
        OutlinedButton(onClick = actions.onOpenSettings, modifier = modifier) {
            Text(text = stringResource(R.string.source_health_connect_open_settings), style = typography.label)
        }
    } else {
        Button(onClick = actions.onAllow, modifier = modifier) {
            Text(text = stringResource(R.string.source_health_connect_allow), style = typography.label)
        }
    }
}

@Composable
private fun refreshButton(state: HealthConnectSourceUiState, actions: HealthConnectSourceActions, modifier: Modifier) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Button(onClick = actions.onRefresh, modifier = modifier) {
        if (state.isSyncing) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = LocalContentColor.current,
                strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(DdiaryDimensions.space2))
        }
        Text(text = stringResource(R.string.common_refresh), style = typography.label)
    }
}

@Composable
private fun statusLine(state: HealthConnectSourceUiState): String = when (val row = state.row) {
    HealthConnectRowState.Checking -> ""
    HealthConnectRowState.NotInstalled -> stringResource(R.string.source_health_connect_not_installed)
    HealthConnectRowState.NeedsUpdate -> stringResource(R.string.source_health_connect_update)
    is HealthConnectRowState.AccessNeeded -> stringResource(R.string.source_health_connect_needs_access)
    is HealthConnectRowState.Connected -> lastSyncLine(row.lastSuccessAtMs, state.nowMs)
    is HealthConnectRowState.Failed -> lastSyncLine(row.lastSuccessAtMs, state.nowMs)
}

@Composable
private fun lastSyncLine(lastSuccessAtMs: Long?, nowMs: Long): String =
    if (lastSuccessAtMs == null) {
        stringResource(R.string.source_health_connect_never_synced)
    } else {
        stringResource(
            R.string.source_health_connect_connected,
            stringResource(R.string.home_tile_age_ago, ageText(ageBetweenUtcMs(lastSuccessAtMs, nowMs))),
        )
    }
