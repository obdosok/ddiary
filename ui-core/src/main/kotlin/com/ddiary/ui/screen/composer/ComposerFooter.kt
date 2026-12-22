package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.screen.manualglucose.saveErrorBanner
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

@Composable
internal fun sheetFooter(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    typography: DdiaryTypography,
) {
    val editing = state.editingRecordId != null
    if (editing) {
        saveErrorBanner(visible = state.deleteErrorVisible, messageRes = R.string.delete_error)
    }
    when (state.selectedTab) {
        ComposerTab.MEAL -> mealFooter(state, viewModel, typography, editing)

        ComposerTab.INSULIN -> {
            saveErrorBanner(visible = state.insulin.saveErrorVisible, messageRes = R.string.insulin_save_error)
            footerActions(
                editing = editing,
                save = FooterSave(
                    isSaving = state.insulin.isSaving,
                    enabled = !state.isDeleting,
                    onSave = viewModel.insulinForm::onSaveClicked,
                    savingLabelRes = R.string.insulin_saving,
                ),
                onDelete = viewModel.recordActions::onDeleteRequested,
                typography = typography,
            )
        }

        ComposerTab.ACTIVITY -> {
            saveErrorBanner(visible = state.activity.saveErrorVisible, messageRes = R.string.insulin_save_error)
            footerActions(
                editing = editing,
                save = FooterSave(
                    isSaving = state.activity.isSaving,
                    enabled = !state.isDeleting &&
                        viewModel.activityForm.validationOf(state) is ActivityValidation.Valid,
                    onSave = viewModel.activityForm.saving::onSaveClicked,
                    savingLabelRes = R.string.insulin_saving,
                ),
                onDelete = { state.editingRecordId?.let(viewModel.activityForm.deleting::onDeleteRequested) },
                typography = typography,
            )
        }

        ComposerTab.GLUCOSE -> {
            saveErrorBanner(visible = state.glucose.saveErrorVisible)
            footerActions(
                editing = editing,
                save = FooterSave(
                    isSaving = state.glucose.isSaving,
                    enabled = !state.isDeleting,
                    onSave = viewModel.glucoseForm::onSaveClicked,
                    savingLabelRes = R.string.manual_glucose_saving,
                ),
                onDelete = viewModel.recordActions::onDeleteRequested,
                typography = typography,
            )
        }
    }
}

@Composable
private fun mealFooter(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    typography: DdiaryTypography,
    editing: Boolean,
) {
    // A new meal shows Save with the first component; the search screen has no buttons, only a save failure
    // (UI spec 0003 section 2a).
    val hasEntries = !state.searchScreen() && (editing || state.meal.components.isNotEmpty())
    if (state.meal.noComponentsError) {
        Text(
            text = stringResource(R.string.meal_error_no_components),
            color = DdiaryColors.from(MaterialTheme.colorScheme).validationError,
            style = typography.meta,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    saveErrorBanner(visible = state.meal.saveErrorVisible, messageRes = R.string.meal_save_error)
    if (hasEntries) {
        footerActions(
            editing = editing,
            save = FooterSave(
                isSaving = state.meal.isSaving,
                enabled = !state.isDeleting && !state.meal.ai.inFlight,
                onSave = viewModel.mealForm::onSaveClicked,
                savingLabelRes = R.string.meal_saving,
                labelRes = if (state.meal.hasCheckedValue) R.string.ai_save_checked else R.string.common_save,
            ),
            onDelete = viewModel.recordActions::onDeleteRequested,
            typography = typography,
        )
    }
}

private data class FooterSave(
    val isSaving: Boolean,
    val enabled: Boolean,
    val onSave: () -> Unit,
    val savingLabelRes: Int,
    val labelRes: Int = R.string.common_save,
)

@Composable
private fun footerActions(
    editing: Boolean,
    save: FooterSave,
    onDelete: () -> Unit,
    typography: DdiaryTypography,
) {
    if (!editing) {
        saveButton(
            save = save,
            typography = typography,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
    ) {
        TextButton(
            onClick = onDelete,
            enabled = save.enabled && !save.isSaving,
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.composer_delete), style = typography.label)
        }
        saveButton(
            save = save,
            typography = typography,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun saveButton(
    save: FooterSave,
    typography: DdiaryTypography,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = save.onSave,
        enabled = save.enabled && !save.isSaving,
        modifier = modifier
            .height(DdiaryDimensions.primaryActionHeight)
            .semantics { if (save.isSaving) liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            text = stringResource(if (save.isSaving) save.savingLabelRes else save.labelRes),
            style = typography.label,
        )
    }
}
