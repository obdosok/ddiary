package com.ddiary.ui.full.forecast

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val ANNOUNCE_THROTTLE_MS = 400L
private const val SIMULATION_DEBOUNCE_MS = 50L
private const val SLIDER_MAX_WIDTH_DP = 105
private const val SLIDER_HEIGHT_DP = 44

/** "2.5" or "0": the plain number of the slider's state description, in the user's decimal separator. */
internal fun formatWhatIfUnits(units: Double, locale: Locale): String = formatUnits(units, locale, minFraction = 0)

/** "0.0" or "2.5": the always visible value of the icon row. */
internal fun formatWhatIfAmount(units: Double, locale: Locale): String = formatUnits(units, locale, minFraction = 1)

private fun formatUnits(units: Double, locale: Locale, minFraction: Int): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = minFraction
        maximumFractionDigits = 1
    }.format(units)

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The What-if control at the start of the Home chart icon row (UI spec 0016 section 2): the stacked label and value,
 * and a slider from 0 in steps of [WHAT_IF_STEP_UNITS]. There is no open or close: 0 is off. The value goes back to 0
 * when the forecast goes away and when the Home tab is left, but not on a rotation. It has no marker, tick, snap or
 * colour that differs between values, and no action but moving the slider and reading the note.
 */
@Composable
internal fun whatIfControl(
    state: ForecastUiState,
    whatIf: WhatIfSimulator,
    model: WhatIfViewModel,
    modifier: Modifier = Modifier,
) {
    val activity = LocalContext.current.findActivity()
    val available = state is ForecastUiState.Success
    DisposableEffect(model) {
        onDispose { if (activity?.isChangingConfigurations != true) model.reset() }
    }
    LaunchedEffect(available) { if (!available) model.reset() }
    LaunchedEffect(model.step, state, whatIf) {
        model.simulated = when {
            state !is ForecastUiState.Success -> null
            model.step == 0 -> state
            else -> {
                delay(SIMULATION_DEBOUNCE_MS)
                whatIf.simulate(whatIfUnits(model.step))
            }
        }
    }
    val reason = forecastReason(state)
    whatIfRow(model.step, available, reason, onStepChange = model::moveTo, modifier = modifier)
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun whatIfRow(
    step: Int,
    enabled: Boolean,
    reason: String?,
    onStepChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val amount = stringResource(R.string.full_whatif_amount, formatWhatIfAmount(whatIfUnits(step), locale))
    val spoken = stringResource(R.string.full_whatif_value, formatWhatIfUnits(whatIfUnits(step), locale))
    var announced by remember { mutableStateOf(spoken) }
    LaunchedEffect(spoken) {
        delay(ANNOUNCE_THROTTLE_MS)
        announced = spoken
    }
    val thumbSource = remember { MutableInteractionSource() }
    val sliderDescription = stringResource(R.string.full_whatif_slider_description)
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        whatIfLabel(amount, announced)
        Slider(
            value = step.toFloat(),
            onValueChange = { onStepChange(it.roundToInt()) },
            enabled = enabled,
            valueRange = 0f..WHAT_IF_STEPS.toFloat(),
            steps = WHAT_IF_STEPS - 1,
            colors = SliderDefaults.colors(
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            interactionSource = thumbSource,
            thumb = {
                Box(Modifier.size(SLIDER_HEIGHT_DP.dp), contentAlignment = Alignment.Center) {
                    SliderDefaults.Thumb(thumbSource, enabled = enabled)
                }
            },
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = SLIDER_MAX_WIDTH_DP.dp)
                .height(SLIDER_HEIGHT_DP.dp)
                .semantics {
                    contentDescription = sliderDescription
                    stateDescription = reason ?: spoken
                },
        )
    }
}

/** "What if" over the value; a tap shows the note. The value stays visible at every font scale. */
@Composable
private fun whatIfLabel(amount: String, announced: String) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    var noteShown by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .heightIn(min = SLIDER_HEIGHT_DP.dp)
            .clickable(role = Role.Button) { noteShown = true }
            .padding(end = DdiaryDimensions.space2),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.full_whatif_label),
            style = typography.meta,
            color = colors.glucoseUnit,
            maxLines = 1,
        )
        Text(
            text = amount,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announced
            },
        )
        if (noteShown) {
            Popup(
                alignment = Alignment.BottomStart,
                onDismissRequest = { noteShown = false },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    shadowElevation = DdiaryDimensions.space1,
                ) {
                    Text(
                        text = stringResource(R.string.full_whatif_note),
                        style = typography.meta,
                        modifier = Modifier.padding(DdiaryDimensions.space2),
                    )
                }
            }
        }
    }
}
