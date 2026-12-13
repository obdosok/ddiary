package com.ddiary.ui.screen.manualglucose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun entrySection(
    state: ManualGlucoseUiState,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenTimePicker: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.fieldSpacing)) {
        glucoseValueField(state = state, onValueChange = onValueChange)
        dateTimeButtons(state = state, onOpenDatePicker = onOpenDatePicker, onOpenTimePicker = onOpenTimePicker)
        saveButton(isSaving = state.isSaving, onSave = onSave)
        saveErrorBanner(visible = state.saveErrorVisible)
    }
}

@Composable
private fun glucoseValueField(state: ManualGlucoseUiState, onValueChange: (String) -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val focusManager = LocalFocusManager.current
    val errorText = state.validationError?.let { stringResource(it.messageRes) }.orEmpty()
    Column {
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
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            singleLine = true,
        )
        if (errorText.isNotEmpty()) {
            Text(
                text = errorText,
                color = colors.validationError,
                style = typography.supporting,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun dateTimeButtons(
    state: ManualGlucoseUiState,
    onOpenDatePicker: () -> Unit,
    onOpenTimePicker: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val dateText = remember(locale, state.selectedDate) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(state.selectedDate)
    }
    val timeText = remember(locale, state.selectedTime) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(state.selectedTime)
    }
    val enabled = !state.isSaving
    Row(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.fieldSpacing)) {
        pickerButton(
            label = stringResource(R.string.manual_glucose_date_label),
            value = dateText,
            enabled = enabled,
            onClick = onOpenDatePicker,
            modifier = Modifier.weight(1f),
        )
        pickerButton(
            label = stringResource(R.string.manual_glucose_time_label),
            value = timeText,
            enabled = enabled,
            onClick = onOpenTimePicker,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun pickerButton(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            Text(text = label, style = typography.label)
            Text(text = value, style = typography.body)
        }
    }
}

@Composable
private fun saveButton(isSaving: Boolean, onSave: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Button(
        onClick = onSave,
        enabled = !isSaving,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .semantics { if (isSaving) liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            text = stringResource(if (isSaving) R.string.manual_glucose_saving else R.string.common_save),
            style = typography.label,
        )
    }
}

@Composable
private fun saveErrorBanner(visible: Boolean) {
    if (visible) {
        val colors = DdiaryColors.from(MaterialTheme.colorScheme)
        val typography = DdiaryTypography.from(MaterialTheme.typography)
        Surface(color = colors.validationErrorContainer, shape = MaterialTheme.shapes.small) {
            Text(
                text = stringResource(R.string.manual_glucose_save_error),
                color = colors.validationErrorOnContainer,
                style = typography.body,
                modifier = Modifier
                    .padding(DdiaryDimensions.screenPadding)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

private val ManualGlucoseValidationError.messageRes: Int
    get() = when (this) {
        ManualGlucoseValidationError.REQUIRED -> R.string.manual_glucose_error_required
        ManualGlucoseValidationError.NOT_A_NUMBER -> R.string.manual_glucose_error_not_a_number
        ManualGlucoseValidationError.NOT_POSITIVE -> R.string.manual_glucose_error_not_positive
    }

private val DisplayUnit.hintRes: Int
    get() = when (this) {
        DisplayUnit.MG_DL -> R.string.manual_glucose_value_hint_mg_dl
        DisplayUnit.MMOL_L -> R.string.manual_glucose_value_hint_mmol_l
    }

private val DisplayUnit.unitLabelRes: Int
    get() = when (this) {
        DisplayUnit.MG_DL -> R.string.manual_glucose_unit_mg_dl
        DisplayUnit.MMOL_L -> R.string.manual_glucose_unit_mmol_l
    }
