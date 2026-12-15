package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Editor-only air-shot switch: a real Role.Switch row with its label (UI spec 0002). */
@Composable
internal fun airShotRow(
    isAirShot: Boolean,
    enabled: Boolean,
    onAirShotChanged: (Boolean) -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .toggleable(
                value = isAirShot,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onAirShotChanged,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Text(
            text = stringResource(R.string.insulin_air_shot),
            style = typography.body,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = isAirShot, onCheckedChange = null, enabled = enabled)
    }
}
