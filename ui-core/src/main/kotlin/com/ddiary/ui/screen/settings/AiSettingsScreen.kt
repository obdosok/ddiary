package com.ddiary.ui.screen.settings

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.diary.AiProvider
import com.ddiary.ui.R
import com.ddiary.ui.screen.manualglucose.saveErrorBanner
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** AI settings: provider, custom https URL, model, own key, and consent withdrawal (UI spec 0005 section 9). */
@Composable
fun aiSettingsScreen(
    viewModel: AiSettingsViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is AiSettingsUiEffect.NavigateBack) onNavigateBack()
        }
    }
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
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
                text = stringResource(R.string.settings_ai),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            providerChips(state, viewModel::onProviderSelected)
            if (state.provider == AiProvider.CUSTOM) baseUrlField(state, viewModel::onBaseUrlChanged)
            modelField(state, viewModel::onModelChanged)
            keySection(state, viewModel)
            consentRow(state, viewModel::onWithdrawConsentClicked)
            saveErrorBanner(visible = state.saveError, messageRes = R.string.settings_save_error)
            saveButton(state, viewModel::onSaveClicked)
        }
    }
    if (state.removeKeyDialogVisible) {
        removeKeyDialog(
            onRemove = viewModel::onRemoveKeyConfirmed,
            onCancel = { viewModel.onRemoveKeyDialogChanged(false) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun providerChips(state: AiSettingsUiState, onSelected: (AiProvider) -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Text(text = stringResource(R.string.ai_settings_provider), style = typography.label)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            AiProvider.entries.forEach { provider ->
                FilterChip(
                    selected = state.provider == provider,
                    onClick = { onSelected(provider) },
                    enabled = state.isLoaded && !state.isSaving,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = { Text(text = aiProviderLabel(provider), style = typography.label) },
                )
            }
        }
    }
}

@Composable
private fun baseUrlField(state: AiSettingsUiState, onChange: (String) -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    OutlinedTextField(
        value = state.baseUrl,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isSaving,
        label = { Text(text = stringResource(R.string.ai_settings_base_url)) },
        isError = state.baseUrlInvalid,
        supportingText = if (state.baseUrlInvalid) {
            {
                Text(
                    text = stringResource(R.string.ai_settings_https_only),
                    color = colors.validationError,
                    style = typography.meta,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        singleLine = true,
    )
}

@Composable
private fun modelField(state: AiSettingsUiState, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = state.model,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isSaving,
        label = { Text(text = stringResource(R.string.ai_settings_model)) },
        placeholder = { Text(text = stringResource(R.string.ai_settings_model_hint)) },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
        singleLine = true,
    )
}

@Composable
private fun keySection(state: AiSettingsUiState, viewModel: AiSettingsViewModel) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val buttonModifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
    if (state.keyFieldVisible) {
        OutlinedTextField(
            value = state.keyInput.value,
            onValueChange = viewModel::onKeyChanged,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isSaving,
            label = { Text(text = stringResource(R.string.ai_settings_key)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            singleLine = true,
        )
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            Text(
                text = stringResource(R.string.ai_settings_key_saved),
                style = typography.body,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = viewModel::onReplaceKeyClicked,
                enabled = !state.isSaving,
                modifier = buttonModifier,
            ) {
                Text(text = stringResource(R.string.ai_settings_key_replace), style = typography.label)
            }
            TextButton(
                onClick = { viewModel.onRemoveKeyDialogChanged(true) },
                enabled = !state.isSaving,
                modifier = buttonModifier,
            ) {
                Text(text = stringResource(R.string.ai_settings_key_remove), style = typography.label)
            }
        }
    }
}

@Composable
private fun consentRow(state: AiSettingsUiState, onWithdraw: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        val host = state.consentHost
        Text(
            text = if (host != null) {
                stringResource(R.string.ai_settings_consent, host)
            } else {
                stringResource(R.string.ai_settings_consent_none)
            },
            style = typography.body,
            modifier = Modifier.weight(1f),
        )
        if (host != null) {
            TextButton(
                onClick = onWithdraw,
                enabled = !state.isSaving,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.ai_settings_consent_withdraw), style = typography.label)
            }
        }
    }
}

@Composable
private fun saveButton(state: AiSettingsUiState, onClick: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Button(
        onClick = onClick,
        enabled = state.canSave,
        modifier = Modifier
            .fillMaxWidth()
            .height(DdiaryDimensions.primaryActionHeight),
    ) {
        Text(text = stringResource(R.string.common_save), style = typography.label)
    }
}

@Composable
private fun removeKeyDialog(onRemove: () -> Unit, onCancel: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    AlertDialog(
        onDismissRequest = onCancel,
        text = { Text(text = stringResource(R.string.ai_settings_key_remove_body)) },
        confirmButton = {
            TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
                Text(text = stringResource(R.string.ai_settings_key_remove), style = typography.label)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
                Text(text = stringResource(R.string.common_cancel), style = typography.label)
            }
        },
    )
}
