package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** General Settings section: glucose units (UI spec 0005 section 2). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun generalSection(
    displayUnit: DisplayUnit,
    onDisplayUnitSelected: (DisplayUnit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val options = listOf(
        DisplayUnit.MG_DL to R.string.manual_glucose_unit_mg_dl,
        DisplayUnit.MMOL_L to R.string.manual_glucose_unit_mmol_l,
    )
    val buttonColors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Text(
            text = stringResource(R.string.settings_units),
            style = typography.body,
            color = colors.glucoseValue,
            modifier = Modifier.padding(vertical = DdiaryDimensions.space3),
        )
        SingleChoiceSegmentedButtonRow {
            options.forEachIndexed { index, (unit, labelRes) ->
                SegmentedButton(
                    selected = unit == displayUnit,
                    onClick = { onDisplayUnitSelected(unit) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    colors = buttonColors,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = { Text(text = stringResource(labelRes)) },
                )
            }
        }
    }
}
