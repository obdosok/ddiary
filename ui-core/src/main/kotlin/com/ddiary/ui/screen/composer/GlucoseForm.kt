package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.ddiary.ui.R
import com.ddiary.ui.screen.manualglucose.hintRes
import com.ddiary.ui.screen.manualglucose.messageRes
import com.ddiary.ui.screen.manualglucose.unitLabelRes
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Glucose form of the composer sheet: value field, inline error, and the neutral range hint
 * (docs/specs/ui/0001-manual-glucose.md section 2).
 */
@Composable
internal fun glucoseForm(state: GlucoseFormUiState, onValueChange: (String) -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val focusManager = LocalFocusManager.current
    val errorText = state.validationError?.let { stringResource(it.messageRes) }.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        OutlinedTextField(
            value = state.valueText,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { if (errorText.isNotEmpty()) error(errorText) },
            enabled = !state.isSaving,
            label = { Text(text = stringResource(R.string.manual_glucose_value_label)) },
            placeholder = { Text(text = stringResource(state.displayUnit.hintRes)) },
            trailingIcon = {
                Text(
                    text = stringResource(state.displayUnit.unitLabelRes),
                    style = typography.label,
                    color = colors.glucoseUnit,
                )
            },
            isError = state.validationError != null,
            textStyle = typography.valueLarge,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            singleLine = true,
        )
        if (errorText.isNotEmpty()) {
            Text(
                text = errorText,
                color = colors.validationError,
                style = typography.meta,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Text(
            text = stringResource(R.string.manual_glucose_range_hint, state.rangeText),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
}
