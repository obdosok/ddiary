package com.ddiary.ui.full.forecast

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryDimensions

/**
 * Forecast chip of the fullscreen chart (UI spec 0016 section 2): a toggle that is disabled while there is no
 * forecast, with the reason as its state description and in the caption right under it.
 */
@Composable
internal fun forecastChip(state: ForecastUiState, chip: ForecastChipControl, modifier: Modifier = Modifier) {
    val enabled = state.canToggle
    val reason = forecastReason(state)
    FilterChip(
        selected = chip.overlayOn && enabled,
        onClick = { chip.onOverlayChange(!chip.overlayOn) },
        enabled = enabled,
        label = { Text(stringResource(R.string.full_forecast_chip)) },
        modifier = modifier
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .semantics { if (reason != null) stateDescription = reason },
    )
}
