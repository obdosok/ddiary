package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.R
import com.ddiary.ui.screen.composer.discardDialog
import com.ddiary.ui.screen.manualglucose.saveErrorBanner
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Injection site add/rename form with Hide, error banner, and the discard confirmation (UI spec 0005). */
@Composable
fun siteEditForm(
    viewModel: SiteEditViewModel,
    siteId: String?,
    onReturnToSites: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(siteId) { viewModel.onOpened(siteId) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is SiteEditViewModel.Effect.ReturnToSites) onReturnToSites()
        }
    }
    siteEditContent(state = state, viewModel = viewModel, contentPadding = contentPadding, modifier = modifier)
    if (!state.isLoading && state.hideDialogVisible) {
        hideEntryDialog(
            name = state.openingName,
            onCancel = { viewModel.onHideAction(SiteEditViewModel.HideAction.CANCEL) },
            onHide = { viewModel.onHideAction(SiteEditViewModel.HideAction.CONFIRM) },
            messageRes = R.string.sites_hide_message,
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
private fun siteEditContent(
    state: SiteEditUiState,
    viewModel: SiteEditViewModel,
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
                    text = stringResource(if (state.isEditing) R.string.composer_title_edit else R.string.sites_add),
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
                siteEditFields(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun siteEditFields(state: SiteEditUiState, viewModel: SiteEditViewModel) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    saveErrorBanner(visible = state.saveErrorVisible, messageRes = R.string.insulin_save_error)
    nameField(state = state, viewModel = viewModel)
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
            onClick = { viewModel.onHideAction(SiteEditViewModel.HideAction.OPEN) },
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
private fun nameField(state: SiteEditUiState, viewModel: SiteEditViewModel) {
    val errorRes = when (state.nameError) {
        SiteEditUiState.NameError.REQUIRED -> R.string.catalog_error_name_required
        SiteEditUiState.NameError.TOO_LONG -> R.string.catalog_error_name_too_long
        SiteEditUiState.NameError.TAKEN -> R.string.catalog_error_name_taken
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
