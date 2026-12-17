package com.ddiary.ui.screen.composer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val BUILT_IN_UNITS = listOf(
    NaturalUnit.G,
    NaturalUnit.ML,
    NaturalUnit.PIECE,
    NaturalUnit.SLICE,
    NaturalUnit.PORTION,
    NaturalUnit.CUP,
    NaturalUnit.BOWL,
    NaturalUnit.TSP,
    NaturalUnit.TBSP,
)

@Composable
internal fun naturalUnitLabel(unit: NaturalUnit): String =
    unitLabelRes(unit.code)?.let { stringResource(it) } ?: unit.code

private fun unitLabelRes(code: String): Int? = when (code) {
    "g" -> R.string.meal_unit_g
    "ml" -> R.string.meal_unit_ml
    "piece" -> R.string.meal_unit_piece
    "slice" -> R.string.meal_unit_slice
    "portion" -> R.string.meal_unit_portion
    "cup" -> R.string.meal_unit_cup
    "bowl" -> R.string.meal_unit_bowl
    "tsp" -> R.string.meal_unit_tsp
    "tbsp" -> R.string.meal_unit_tbsp
    else -> null
}

/** Unit list dialog: built-in units in the app language and a typed user unit (UI spec 0003 section 4). */
@Composable
internal fun mealUnitDialog(
    current: NaturalUnit,
    onSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val customLabel = stringResource(R.string.meal_unit_custom)
    var customUnit by remember { mutableStateOf("") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier
                .fillMaxWidth()
                .padding(DdiaryDimensions.screenPadding),
        ) {
            Column(
                modifier = Modifier.padding(DdiaryDimensions.screenPadding),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            ) {
                Text(
                    text = stringResource(R.string.meal_unit_dialog_title),
                    style = typography.title,
                )
                unitOptions(current = current, onSelected = onSelected, typography = typography)
                customUnitField(
                    value = customUnit,
                    label = customLabel,
                    onValueChange = { customUnit = it },
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = { onSelected(customUnit) },
                        enabled = customUnit.isNotBlank(),
                        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    ) {
                        Text(text = stringResource(R.string.meal_unit_use), style = typography.label)
                    }
                }
            }
        }
    }
}

@Composable
private fun unitOptions(
    current: NaturalUnit,
    onSelected: (String) -> Unit,
    typography: DdiaryTypography,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        BUILT_IN_UNITS.forEach { unit ->
            val selected = unit == current
            val label = naturalUnitLabel(unit)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DdiaryDimensions.minTouchTarget)
                    .clickable { onSelected(unit.code) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            ) {
                RadioButton(selected = selected, onClick = null)
                Text(text = label, style = typography.body)
            }
        }
    }
}

@Composable
private fun customUnitField(
    value: String,
    label: String,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(text = label) },
        singleLine = true,
    )
}
