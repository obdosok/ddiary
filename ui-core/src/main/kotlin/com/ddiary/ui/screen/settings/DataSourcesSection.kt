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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.screen.home.ageBetweenUtcMs
import com.ddiary.ui.screen.home.ageText
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Data sources Settings section: companion, Health Connect and later sources rows (UI specs 0006, 0018). */
@Composable
fun dataSourcesSection(
    state: DataSourcesUiState,
    actions: DataSourcesActions,
    modifier: Modifier = Modifier,
    healthConnect: HealthConnectSourceUiState = HealthConnectSourceUiState(),
    healthConnectActions: HealthConnectSourceActions = HealthConnectSourceActions(),
) {
    Column(modifier = modifier.fillMaxWidth()) {
        companionRow(state = state, actions = actions)
        healthConnectSourceRow(state = healthConnect, actions = healthConnectActions)
        laterSourcesRow()
    }
}

/** The local companion row of the Data sources section. */
@Composable
internal fun companionRow(state: DataSourcesUiState, actions: DataSourcesActions) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .padding(vertical = DdiaryDimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = DdiaryDimensions.space2),
        ) {
            Text(
                text = stringResource(R.string.sources_companion),
                style = typography.body,
                color = colors.glucoseValue,
            )
            Text(
                text = companionStatusLine(state),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
        }
        companionAction(state = state, actions = actions)
    }
}

/** The "later" row that names the sources still to come. */
@Composable
internal fun laterSourcesRow() {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = DdiaryDimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.sources_later),
            style = typography.body,
            color = colors.glucoseValue,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.sources_later_status),
            style = typography.body,
            color = colors.glucoseUnit,
        )
    }
}

@Composable
private fun companionAction(state: DataSourcesUiState, actions: DataSourcesActions) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val buttonModifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
    if (state.status is LocalCompanionStatus.NewInstallation) {
        OutlinedButton(onClick = actions.onReview, modifier = buttonModifier) {
            Text(text = stringResource(R.string.sources_review), style = typography.label)
        }
    } else {
        Button(onClick = actions.onRefresh, modifier = buttonModifier) {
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
}

@Composable
private fun companionStatusLine(state: DataSourcesUiState): String = when (val status = state.status) {
    LocalCompanionStatus.NeverSynced -> stringResource(R.string.sources_status_never)
    LocalCompanionStatus.NewInstallation -> stringResource(R.string.sources_status_new_installation)
    is LocalCompanionStatus.Connected -> stringResource(
        R.string.sources_status_connected,
        syncedTimeText(status.localTime),
        ageText(ageBetweenUtcMs(status.lastSuccessAtMs, state.nowMs)),
    )
    is LocalCompanionStatus.NotResponding -> stringResource(
        R.string.sources_status_not_responding,
        ageText(ageBetweenUtcMs(status.lastSuccessAtMs, state.nowMs)),
    )
}

@Composable
private fun syncedTimeText(localTime: LocalTime): String {
    val formatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    return remember(localTime, formatter) { formatter.format(localTime) }
}
