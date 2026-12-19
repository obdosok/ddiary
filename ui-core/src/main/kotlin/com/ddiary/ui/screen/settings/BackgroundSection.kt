package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Settings → Background updates (UI spec 0015 section 2): the service switch, the notification,
 * exact-timing (absent when [BackgroundUiState.exactTimingAllowed] is null) and battery rows, and
 * the lock-screen switch.
 */
@Composable
fun backgroundSection(
    state: BackgroundUiState,
    actions: BackgroundActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        switchRow(
            label = stringResource(R.string.background_section),
            checked = state.enabled,
            onCheckedChange = actions.onEnabledChange,
        )
        state.notificationsAllowed?.let { allowed ->
            permissionRow(
                texts = PermissionTexts(
                    label = stringResource(R.string.background_notifications),
                    good = stringResource(R.string.background_allowed),
                    bad = stringResource(R.string.background_not_allowed),
                    action = stringResource(R.string.background_allow),
                ),
                good = allowed,
                onAction = actions.onAllowNotifications,
            )
        }
        state.exactTimingAllowed?.let { allowed ->
            permissionRow(
                texts = PermissionTexts(
                    label = stringResource(R.string.background_exact_timing),
                    good = stringResource(R.string.background_allowed),
                    bad = stringResource(R.string.background_not_allowed),
                    action = stringResource(R.string.background_allow),
                ),
                good = allowed,
                onAction = actions.onAllowExactTiming,
                helper = if (allowed) null else stringResource(R.string.background_exact_timing_helper),
            )
        }
        permissionRow(
            texts = PermissionTexts(
                label = stringResource(R.string.background_battery),
                good = stringResource(R.string.background_not_optimised),
                bad = stringResource(R.string.background_optimised),
                action = stringResource(R.string.background_change),
            ),
            good = state.batteryOptimisationIgnored,
            onAction = actions.onChangeBattery,
            helper = stringResource(R.string.background_battery_helper),
        )
        switchRow(
            label = stringResource(R.string.background_lock_screen),
            checked = state.showOnLockScreen,
            onCheckedChange = actions.onLockScreenChange,
        )
        watchServerRow(state.watch, actions)
    }
}

@Composable
internal fun switchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = DdiaryDimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = typography.body, color = colors.glucoseValue, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

private data class PermissionTexts(val label: String, val good: String, val bad: String, val action: String)

@Composable
private fun permissionRow(
    texts: PermissionTexts,
    good: Boolean,
    onAction: () -> Unit,
    helper: String? = null,
) {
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
                .padding(end = DdiaryDimensions.space2)
                .semantics(mergeDescendants = true) {},
        ) {
            Text(text = texts.label, style = typography.body, color = colors.glucoseValue)
            Text(text = if (good) texts.good else texts.bad, style = typography.meta, color = colors.glucoseUnit)
            helper?.let { Text(text = it, style = typography.meta, color = colors.glucoseUnit) }
        }
        if (!good) {
            OutlinedButton(onClick = onAction, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
                Text(text = texts.action, style = typography.label)
            }
        }
    }
}
