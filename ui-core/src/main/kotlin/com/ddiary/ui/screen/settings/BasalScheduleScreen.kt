package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.R
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.composer.discardDialog
import com.ddiary.ui.screen.composer.insulinPicker
import com.ddiary.ui.screen.composer.messageRes
import com.ddiary.ui.screen.manualglucose.saveErrorBanner
import com.ddiary.ui.screen.manualglucose.timePickerDialog
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.time.LocalTime

private const val CARET = "\u25BE"
private const val ELLIPSIS = "\u2026"

/** Basal schedule screen: frequency chips, per-dose time and standard dose, insulin chip, Save (UI spec 0005). */
@Composable
fun basalScheduleScreen(
    viewModel: BasalScheduleViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is BasalScheduleUiEffect.NavigateBack) onNavigateBack()
        }
    }
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { InsulinDoseFormatter(locale) }
    Surface(modifier = modifier.fillMaxSize(), color = colors.screenBackground) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.sectionGap),
        ) {
            Text(
                text = stringResource(R.string.settings_basal_schedule),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            frequencyChips(state, viewModel::onFrequencySelected)
            if (state.frequency != BasalFrequency.OFF) {
                doseFields(state, formatter, viewModel)
                if (state.timesTooClose) timesTooCloseError()
                insulinChip(state, viewModel::onInsulinClicked)
            }
            saveErrorBanner(visible = state.saveError, messageRes = R.string.insulin_save_error)
            saveButton(state, viewModel::onSaveClicked)
        }
    }
    basalDialogs(state, viewModel)
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun frequencyChips(state: BasalScheduleUiState, onSelected: (BasalFrequency) -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        BasalFrequency.entries.forEach { frequency ->
            FilterChip(
                selected = state.frequency == frequency,
                onClick = { onSelected(frequency) },
                enabled = state.isLoaded && !state.isSaving,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(text = stringResource(frequency.labelRes), style = typography.label) },
            )
        }
    }
}

@Composable
private fun doseFields(
    state: BasalScheduleUiState,
    formatter: InsulinDoseFormatter,
    viewModel: BasalScheduleViewModel,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val focusManager = LocalFocusManager.current
    val doseCount = if (state.frequency == BasalFrequency.TWICE) 2 else 1
    for (dose in 1..doseCount) {
        val time = state.timeFor(dose)
        val doseText = if (dose == 1) state.firstDoseText else state.secondDoseText
        val error = if (dose == 1) state.firstDoseError else state.secondDoseError
        val errorText = error?.let { stringResource(it.messageRes) }.orEmpty()
        Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
            settingRow(
                label = stringResource(R.string.basal_dose_time, dose),
                onClick = if (!state.isLoaded || state.isSaving) null else ({ viewModel.onDoseTimeClicked(dose) }),
            ) {
                if (time != null) {
                    Text(text = formatter.formatTimeOfDay(time), style = typography.body, color = colors.glucoseUnit)
                }
            }
            OutlinedTextField(
                value = doseText,
                onValueChange = { viewModel.onDoseTextChanged(dose, it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { if (errorText.isNotEmpty()) error(errorText) },
                enabled = state.isLoaded && !state.isSaving,
                label = { Text(text = stringResource(R.string.basal_standard_dose)) },
                trailingIcon = {
                    Text(
                        text = stringResource(R.string.insulin_unit),
                        style = typography.label,
                        color = colors.glucoseUnit,
                    )
                },
                isError = errorText.isNotEmpty(),
                supportingText = errorText.takeIf { message -> message.isNotEmpty() }?.let { message ->
                    {
                        Text(
                            text = message,
                            color = colors.validationError,
                            style = typography.meta,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                },
                textStyle = typography.valueLarge,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                singleLine = true,
            )
        }
    }
}

@Composable
private fun timesTooCloseError() {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = stringResource(R.string.basal_error_times_too_close),
        color = colors.validationError,
        style = typography.meta,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun insulinChip(state: BasalScheduleUiState, onClick: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = stringResource(R.string.insulin_picker_title),
        style = typography.label,
        color = colors.glucoseUnit,
    )
    AssistChip(
        onClick = onClick,
        enabled = state.isLoaded && !state.isSaving,
        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        label = {
            val name = state.basalInsulins.firstOrNull { it.id == state.insulinId }?.name
            Text(text = name ?: ELLIPSIS, style = typography.label)
        },
        trailingIcon = {
            Text(text = CARET, style = typography.label, modifier = Modifier.clearAndSetSemantics {})
        },
    )
}

@Composable
private fun saveButton(state: BasalScheduleUiState, onClick: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Button(
        onClick = onClick,
        enabled = state.isLoaded && state.isValid && !state.isSaving,
        modifier = Modifier
            .fillMaxWidth()
            .height(DdiaryDimensions.primaryActionHeight),
    ) {
        Text(
            text = stringResource(if (state.isSaving) R.string.insulin_saving else R.string.common_save),
            style = typography.label,
        )
    }
}

@Composable
private fun basalDialogs(state: BasalScheduleUiState, viewModel: BasalScheduleViewModel) {
    state.timePickerDose?.let { dose ->
        timePickerDialog(
            initialTime = state.timeFor(dose) ?: LocalTime.MIDNIGHT,
            onTimeSelected = viewModel::onDoseTimeSelected,
            onDismiss = viewModel::onPickerDismissed,
        )
    }
    if (state.insulinPickerVisible) {
        insulinPicker(
            insulins = state.basalInsulins,
            selectedId = state.insulinId,
            onSelected = viewModel::onInsulinSelected,
            onDismiss = viewModel::onPickerDismissed,
        )
    }
    if (state.discardDialogVisible) {
        discardDialog(
            onKeepEditing = { viewModel.onDiscardDecision(keepEditing = true) },
            onDiscard = { viewModel.onDiscardDecision(keepEditing = false) },
        )
    }
}

private val BasalFrequency.labelRes: Int
    get() = when (this) {
        BasalFrequency.OFF -> R.string.basal_frequency_off
        BasalFrequency.ONCE -> R.string.basal_frequency_once
        BasalFrequency.TWICE -> R.string.basal_frequency_twice
    }
