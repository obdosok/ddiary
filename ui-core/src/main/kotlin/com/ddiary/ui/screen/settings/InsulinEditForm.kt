package com.ddiary.ui.screen.settings

import android.view.ViewTreeObserver
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.R
import com.ddiary.ui.screen.composer.discardDialog
import com.ddiary.ui.screen.manualglucose.saveErrorBanner
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Insulin add/edit form with Hide, error banner, and the discard confirmation (UI spec 0005). */
@Composable
fun insulinEditForm(
    viewModel: InsulinEditViewModel,
    insulinId: String?,
    onReturnToCatalog: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(insulinId) { viewModel.onOpened(insulinId) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is InsulinEditViewModel.Effect.ReturnToCatalog) onReturnToCatalog()
        }
    }
    insulinEditContent(state = state, viewModel = viewModel, contentPadding = contentPadding, modifier = modifier)
    if (!state.isLoading && state.hideDialogVisible) {
        hideEntryDialog(
            name = state.openingName,
            onCancel = { viewModel.onHideAction(InsulinEditViewModel.HideAction.CANCEL) },
            onHide = { viewModel.onHideAction(InsulinEditViewModel.HideAction.CONFIRM) },
        )
    }
    if (!state.isLoading && state.discardDialogVisible) {
        discardDialog(
            onKeepEditing = { viewModel.onDiscardAnswered(false) },
            onDiscard = { viewModel.onDiscardAnswered(true) },
        )
    }
}

@Composable
private fun insulinEditContent(
    state: InsulinEditUiState,
    viewModel: InsulinEditViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(modifier = modifier.fillMaxSize(), color = colors.screenBackground) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(if (state.isEditing) R.string.composer_title_edit else R.string.catalog_add),
                    style = typography.title,
                    color = colors.glucoseValue,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                AssistChip(
                    onClick = viewModel::onBackRequested,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = { Text(text = stringResource(R.string.common_cancel), style = typography.label) },
                )
            }
            if (!state.isLoading) {
                insulinEditFields(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun insulinEditFields(state: InsulinEditUiState, viewModel: InsulinEditViewModel) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    saveErrorBanner(visible = state.saveErrorVisible, messageRes = R.string.insulin_save_error)
    nameField(state = state, viewModel = viewModel)
    typeSection(state = state, viewModel = viewModel)
    timingField(R.string.catalog_onset, state.onset, !state.isSaving, viewModel::onOnsetChanged)
    timingField(R.string.catalog_peak, state.peak, !state.isSaving, viewModel::onPeakChanged)
    timingField(R.string.catalog_duration, state.duration, !state.isSaving, viewModel::onDurationChanged)
    Button(
        onClick = viewModel::onSaveClicked,
        enabled = !state.isSaving,
        modifier = Modifier
            .fillMaxWidth()
            .height(DdiaryDimensions.primaryActionHeight),
    ) {
        Text(
            text = stringResource(if (state.isSaving) R.string.insulin_saving else R.string.common_save),
            style = typography.label,
        )
    }
    if (state.isEditing) {
        TextButton(
            onClick = { viewModel.onHideAction(InsulinEditViewModel.HideAction.OPEN) },
            enabled = !state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DdiaryDimensions.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.catalog_hide), style = typography.label)
        }
    }
}

@Composable
private fun nameField(state: InsulinEditUiState, viewModel: InsulinEditViewModel) {
    val errorRes = when (state.nameError) {
        InsulinEditUiState.NameError.REQUIRED -> R.string.catalog_error_name_required
        InsulinEditUiState.NameError.TOO_LONG -> R.string.catalog_error_name_too_long
        InsulinEditUiState.NameError.TAKEN -> R.string.catalog_error_name_taken
        null -> null
    }
    OutlinedTextField(
        value = state.name,
        onValueChange = viewModel::onNameChanged,
        label = { Text(text = stringResource(R.string.catalog_name)) },
        singleLine = true,
        enabled = !state.isSaving,
        isError = errorRes != null,
        supportingText = errorRes?.let { res ->
            {
                Text(
                    text = stringResource(res),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun typeSection(state: InsulinEditUiState, viewModel: InsulinEditViewModel) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Text(
            text = stringResource(R.string.insulin_type_label),
            style = typography.label,
            color = colors.glucoseValue,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            InsulinCategory.entries.forEach { category ->
                val labelRes = if (category == InsulinCategory.BOLUS) {
                    R.string.insulin_type_bolus
                } else {
                    R.string.insulin_type_basal
                }
                FilterChip(
                    selected = state.category == category,
                    onClick = { viewModel.onCategorySelected(category) },
                    enabled = !state.isSaving,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = { Text(text = stringResource(labelRes)) },
                )
            }
        }
        val messageRes = when {
            state.typeLocked -> R.string.catalog_error_type_locked
            state.typeRequired -> R.string.catalog_error_type_required
            else -> null
        }
        if (messageRes != null) {
            Text(
                text = stringResource(messageRes),
                style = typography.meta,
                color = colors.validationError,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun timingField(labelRes: Int, value: String, enabled: Boolean, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = stringResource(labelRes)) },
        singleLine = true,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Shared Hide confirmation of the insulin and site forms; Cancel is focused first (UI spec 0005). */
@Composable
internal fun hideEntryDialog(
    name: String,
    onCancel: () -> Unit,
    onHide: () -> Unit,
    messageRes: Int = R.string.catalog_hide_message,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val cancelFocus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onCancel,
        text = { Text(text = stringResource(messageRes, name)) },
        confirmButton = {
            TextButton(
                onClick = onHide,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.catalog_hide), style = typography.label)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .heightIn(min = DdiaryDimensions.minTouchTarget)
                    .focusRequester(cancelFocus)
                    .focusable(),
            ) {
                Text(text = stringResource(R.string.common_cancel), style = typography.label)
            }
        },
    )
    val view = LocalView.current
    DisposableEffect(view, cancelFocus) {
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) cancelFocus.requestFocus()
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        if (view.hasWindowFocus()) view.post { cancelFocus.requestFocus() }
        onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }
}
