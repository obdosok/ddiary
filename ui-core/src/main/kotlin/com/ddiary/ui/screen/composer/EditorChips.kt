package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

@Composable
internal fun showOnChartChip(enabled: Boolean, onClick: () -> Unit, typography: DdiaryTypography) {
    AssistChip(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        label = {
            Text(
                text = stringResource(R.string.editor_show_on_chart),
                style = typography.label,
            )
        },
    )
}

@Composable
internal fun repeatMealChip(enabled: Boolean, onClick: () -> Unit, typography: DdiaryTypography) {
    AssistChip(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        label = { Text(text = stringResource(R.string.editor_repeat_meal), style = typography.label) },
    )
}
