package com.ddiary.ui.full.model

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.R

/** The screen bound to its state holder; "Saved" goes to [snackbarHostState]. */
@Composable
fun modelParametersRoute(
    viewModel: ModelParametersViewModel,
    unit: DisplayUnit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalContext.current.resources
    LaunchedEffect(viewModel, resources) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ModelParametersEffect.Saved ->
                    snackbarHostState.showSnackbar(resources.getString(R.string.model_params_saved))
            }
        }
    }
    val actions = remember(viewModel, unit) {
        ModelParametersActions(
            onRetry = viewModel::onRetry,
            onWeightClick = { viewModel.onOpen(ModelDialogTarget.Weight, unit) },
            onIsfClick = { viewModel.onOpen(ModelDialogTarget.Isf, unit) },
            onCarbFactorClick = { viewModel.onOpen(ModelDialogTarget.CarbFactor, unit) },
            onEmptyingClick = { viewModel.onOpen(ModelDialogTarget.Emptying(it), unit) },
            onTimingClick = { viewModel.onOpen(ModelDialogTarget.Timing(it), unit) },
            onTextChanged = viewModel::onTextChanged,
            onDurationChanged = viewModel::onDurationChanged,
            onSave = viewModel::onSave,
            onClearOrUseDefault = viewModel::onClearOrUseDefault,
            onCancel = viewModel::onCancel,
        )
    }
    modelParametersScreen(state, unit, actions, modifier, contentPadding)
}
