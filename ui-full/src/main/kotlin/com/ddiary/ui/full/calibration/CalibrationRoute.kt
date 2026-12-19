package com.ddiary.ui.full.calibration

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.R

/** Shows the "Values updated" and "Could not update values" snackbars of [viewModel]'s changes. */
@Composable
fun calibrationSnackbars(viewModel: CalibrationViewModel, snackbarHostState: SnackbarHostState) {
    val resources = LocalContext.current.resources
    LaunchedEffect(viewModel, resources) {
        viewModel.effects.collect { effect ->
            val text = when (effect) {
                CalibrationEffect.ValuesUpdated -> R.string.calibration_values_updated
                CalibrationEffect.UpdateFailed -> R.string.calibration_update_failed
            }
            snackbarHostState.showSnackbar(resources.getString(text))
        }
    }
}

@Composable
fun calibrationActions(viewModel: CalibrationViewModel, onOpenFingerstick: (String) -> Unit): CalibrationActions =
    remember(viewModel, onOpenFingerstick) {
        CalibrationActions(
            onUseChanged = viewModel::onUseChanged,
            onOpenFingerstick = onOpenFingerstick,
            onSettingChanged = viewModel::onSettingChanged,
            onOffConfirm = viewModel::onOffConfirmed,
            onOffDismiss = viewModel::onOffDismissed,
        )
    }

/** The card bound to its state holder, for the slot below the sensor card. */
@Composable
fun calibrationCardRoute(viewModel: CalibrationViewModel, unit: DisplayUnit, onOpenFingerstick: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    calibrationCard(state = state, unit = unit, actions = calibrationActions(viewModel, onOpenFingerstick))
}
