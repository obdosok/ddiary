package com.ddiary.ui.full.forecast

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.ddiary.ui.theme.DdiaryDimensions
import kotlinx.coroutines.delay

private const val SIMULATION_DEBOUNCE_MS = 50L

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The chip row of the fullscreen chart and, while the What-if strip is open, the strip under it. The strip closes
 * when the forecast goes away and when the screen is left, but not on a rotation (UI spec 0016 section 5).
 */
@Composable
internal fun forecastControls(
    state: ForecastUiState,
    chip: ForecastChipControl,
    whatIf: WhatIfSimulator?,
    model: WhatIfViewModel,
) {
    if (whatIf == null) {
        forecastChip(state, chip)
        return
    }
    val activity = LocalContext.current.findActivity()
    val available = state is ForecastUiState.Success
    DisposableEffect(model) {
        onDispose { if (activity?.isChangingConfigurations != true) model.close() }
    }
    LaunchedEffect(available) { if (!available) model.close() }
    LaunchedEffect(model.isOpen, model.step, state, whatIf) {
        model.simulated = when {
            !model.isOpen || state !is ForecastUiState.Success -> null
            model.step == 0 -> state
            else -> {
                delay(SIMULATION_DEBOUNCE_MS)
                whatIf.simulate(whatIfUnits(model.step))
            }
        }
    }
    Column {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            forecastChip(state, chip)
            whatIfChip(state, model.isOpen, onToggle = { if (model.isOpen) model.close() else model.open() })
        }
        if (model.isOpen && available) {
            whatIfStrip(
                step = model.step,
                onStepChange = model::moveTo,
                onClose = model::close,
                modifier = Modifier.padding(horizontal = DdiaryDimensions.space3),
            )
        }
    }
}
