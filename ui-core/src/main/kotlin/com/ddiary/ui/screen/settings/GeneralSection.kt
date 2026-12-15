package com.ddiary.ui.screen.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** General Settings section: glucose units and language (UI spec 0005 section 2). */
@Composable
fun generalSection(
    displayUnit: DisplayUnit,
    onDisplayUnitSelected: (DisplayUnit) -> Unit,
    language: SettingsLanguage?,
    onLanguageClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(modifier = modifier.fillMaxWidth()) {
        settingRow(label = stringResource(R.string.settings_units)) {
            unitsSegmentedButton(selected = displayUnit, onSelected = onDisplayUnitSelected)
        }
        settingRow(
            label = stringResource(R.string.settings_language),
            onClick = if (language != null) onLanguageClick else null,
        ) {
            Text(
                text = language?.displayName ?: stringResource(R.string.settings_language_system),
                style = typography.body,
                color = colors.glucoseUnit,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun unitsSegmentedButton(selected: DisplayUnit, onSelected: (DisplayUnit) -> Unit) {
    val options = listOf(
        DisplayUnit.MG_DL to R.string.manual_glucose_unit_mg_dl,
        DisplayUnit.MMOL_L to R.string.manual_glucose_unit_mmol_l,
    )
    val colors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    SingleChoiceSegmentedButtonRow {
        options.forEachIndexed { index, (unit, labelRes) ->
            SegmentedButton(
                selected = unit == selected,
                onClick = { onSelected(unit) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                colors = colors,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(text = stringResource(labelRes)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun settingRow(
    label: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    value: @Composable () -> Unit,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val interactive = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .then(interactive)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Box(
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text = label, style = typography.body, color = colors.glucoseValue)
        }
        Box(
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            contentAlignment = Alignment.CenterEnd,
        ) {
            value()
        }
    }
}
