package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val CARET = "\u25BE"
private const val ELLIPSIS = "\u2026"

/** Dose, type, and insulin picker of the Insulin form (docs/specs/ui/0002-manual-insulin-logging.md). */
@Composable
internal fun insulinDoseAndTypeSection(
    state: InsulinFormUiState,
    onDoseChange: (String) -> Unit,
    onCategorySelected: (InsulinCategory) -> Unit,
    onInsulinClicked: () -> Unit,
    categoryEnabled: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        insulinDoseField(state = state, onDoseChange = onDoseChange)
        Text(
            text = stringResource(R.string.insulin_type_label),
            style = DdiaryTypography.from(MaterialTheme.typography).label,
        )
        typeAndInsulinChips(
            state = state,
            onCategorySelected = onCategorySelected,
            onInsulinClicked = onInsulinClicked,
            categoryEnabled = categoryEnabled,
        )
    }
}

@Composable
private fun insulinDoseField(state: InsulinFormUiState, onDoseChange: (String) -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val focusManager = LocalFocusManager.current
    val doseDescription = stringResource(R.string.insulin_dose_content_description)
    val errorText = state.doseError()?.let { stringResource(it.messageRes) }.orEmpty()
    OutlinedTextField(
        value = state.doseText,
        onValueChange = onDoseChange,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = doseDescription
                if (errorText.isNotEmpty()) error(errorText)
            },
        enabled = !state.isSaving,
        label = { Text(text = stringResource(R.string.insulin_dose_label)) },
        placeholder = { Text(text = stringResource(R.string.insulin_dose_hint)) },
        trailingIcon = {
            Text(
                text = stringResource(R.string.insulin_unit),
                style = typography.label,
                color = colors.glucoseUnit,
            )
        },
        isError = errorText.isNotEmpty(),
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
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun typeAndInsulinChips(
    state: InsulinFormUiState,
    onCategorySelected: (InsulinCategory) -> Unit,
    onInsulinClicked: () -> Unit,
    categoryEnabled: Boolean,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val chipError = state.insulinError()
    val chipErrorText = chipError?.let { stringResource(it.messageRes) }.orEmpty()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        InsulinCategory.entries.forEach { category ->
            FilterChip(
                selected = state.category == category,
                onClick = { onCategorySelected(category) },
                enabled = !state.isSaving && categoryEnabled,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(text = stringResource(category.labelRes), style = typography.label) },
            )
        }
        AssistChip(
            onClick = onInsulinClicked,
            enabled = !state.isSaving,
            modifier = Modifier
                .heightIn(min = DdiaryDimensions.minTouchTarget)
                .semantics { if (chipErrorText.isNotEmpty()) error(chipErrorText) },
            label = { Text(text = state.selectedInsulinName() ?: ELLIPSIS, style = typography.label) },
            trailingIcon = {
                Text(text = CARET, style = typography.label, modifier = Modifier.clearAndSetSemantics {})
            },
        )
    }
    if (chipErrorText.isNotEmpty()) {
        Text(
            text = chipErrorText,
            color = colors.validationError,
            style = typography.meta,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** The missing-insulin error belongs to the insulin chip, every other inline error to the dose field. */
private fun InsulinFormUiState.doseError(): InsulinValidationError? =
    validationError?.takeIf { it != InsulinValidationError.CHOOSE_INSULIN }

private fun InsulinFormUiState.insulinError(): InsulinValidationError? =
    validationError?.takeIf { it == InsulinValidationError.CHOOSE_INSULIN }

private fun InsulinFormUiState.selectedInsulinName(): String? =
    insulinsOfCategory.firstOrNull { it.id == insulinId }?.name

internal val InsulinValidationError.messageRes: Int
    get() = when (this) {
        InsulinValidationError.REQUIRED -> R.string.insulin_error_required
        InsulinValidationError.NOT_A_NUMBER -> R.string.insulin_error_not_a_number
        InsulinValidationError.NOT_POSITIVE -> R.string.insulin_error_not_positive
        InsulinValidationError.CHOOSE_INSULIN -> R.string.insulin_choose
    }

private val InsulinCategory.labelRes: Int
    get() = when (this) {
        InsulinCategory.BOLUS -> R.string.insulin_type_bolus
        InsulinCategory.BASAL -> R.string.insulin_type_basal
    }
