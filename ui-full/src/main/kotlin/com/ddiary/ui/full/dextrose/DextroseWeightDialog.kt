package com.ddiary.ui.full.dextrose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.util.Locale

/**
 * Dialog for the grams of dextrose in one tablet (UI spec 0014). It starts empty: there is no default and no proposed
 * value, and Save stays off until the typed value is valid.
 */
@Composable
fun dextroseWeightDialog(currentGrams: Double?, onSave: (Double) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) { dextroseWeightDialogContent(currentGrams, onSave, onDismiss) }
}

// The content is separate from the window so UI tests can show it without a dialog window.
@Composable
internal fun dextroseWeightDialogContent(currentGrams: Double?, onSave: (Double) -> Unit, onDismiss: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    var text by rememberSaveable { mutableStateOf(currentGrams?.let { formatGrams(it, Locale.US) }.orEmpty()) }
    val parsed = parseTabletGrams(text)
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(DdiaryDimensions.space6),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            Text(text = stringResource(R.string.full_dextrose_weight_title), style = typography.title)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(text = stringResource(R.string.full_dextrose_weight_field)) },
                singleLine = true,
                isError = text.isNotBlank() && parsed == null,
                supportingText = if (text.isNotBlank() && parsed == null) {
                    {
                        Text(
                            text = stringResource(R.string.full_dextrose_weight_error),
                            style = typography.meta,
                            color = colors.validationError,
                        )
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().heightIn(min = DdiaryDimensions.minTouchTarget),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2, Alignment.End),
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                ) {
                    Text(text = stringResource(CoreR.string.common_cancel), style = typography.label)
                }
                TextButton(
                    onClick = { parsed?.let(onSave) },
                    enabled = parsed != null,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                ) {
                    Text(text = stringResource(CoreR.string.common_save), style = typography.label)
                }
            }
        }
    }
}
