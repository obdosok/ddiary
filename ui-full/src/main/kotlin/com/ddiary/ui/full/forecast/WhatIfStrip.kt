package com.ddiary.ui.full.forecast

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val ANNOUNCE_THROTTLE_MS = 400L

/** "2.5", "3" or "0": the plain number of the value label, in the user's decimal separator. */
internal fun formatWhatIfUnits(units: Double, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 1
    }.format(units)

/** What-if chip next to the Forecast chip; enabled only while there is a forecast (UI spec 0016 section 2). */
@Composable
internal fun whatIfChip(state: ForecastUiState, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val enabled = state is ForecastUiState.Success
    val reason = forecastReason(state)
    FilterChip(
        selected = open && enabled,
        onClick = onToggle,
        enabled = enabled,
        label = { Text(stringResource(R.string.full_whatif_chip)) },
        modifier = modifier
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .semantics { if (reason != null) stateDescription = reason },
    )
}

/**
 * The strip under the chart (UI spec 0016): value label, slider from 0 in steps of [WHAT_IF_STEP_UNITS], the note and
 * Close. It has no marker, tick, snap or colour that differs between values, and no action but moving and closing.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun whatIfStrip(step: Int, onStepChange: (Int) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val label = stringResource(R.string.full_whatif_value, formatWhatIfUnits(whatIfUnits(step), locale))
    var announced by remember { mutableStateOf(label) }
    LaunchedEffect(label) {
        delay(ANNOUNCE_THROTTLE_MS)
        announced = label
    }
    val thumbSource = remember { MutableInteractionSource() }
    val sliderDescription = stringResource(R.string.full_whatif_slider_description)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announced
            },
        )
        Slider(
            value = step.toFloat(),
            onValueChange = { onStepChange(it.roundToInt()) },
            valueRange = 0f..WHAT_IF_STEPS.toFloat(),
            steps = WHAT_IF_STEPS - 1,
            colors = SliderDefaults.colors(
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            interactionSource = thumbSource,
            thumb = {
                Box(Modifier.size(DdiaryDimensions.minTouchTarget), contentAlignment = Alignment.Center) {
                    SliderDefaults.Thumb(thumbSource)
                }
            },
            modifier = Modifier
                .semantics {
                    contentDescription = sliderDescription
                    stateDescription = label
                },
        )
        Text(
            text = stringResource(R.string.full_whatif_note),
            style = typography.meta,
            color = colors.glucoseUnit,
            modifier = Modifier.padding(bottom = DdiaryDimensions.space1),
        )
        TextButton(onClick = onClose, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
            Text(stringResource(R.string.full_whatif_close))
        }
    }
}
