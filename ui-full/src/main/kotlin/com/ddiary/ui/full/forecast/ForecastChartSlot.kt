package com.ddiary.ui.full.forecast

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.extension.ChartBackgroundLayer
import com.ddiary.ui.extension.ChartForecastSlot
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryTheme

private const val FORECAST_EXTEND_MS = 3 * 3_600_000L
private const val REFERENCE_ALPHA = 0.35f

/**
 * Builds the chart forecast slot for [state] (UI spec 0016): the layer and the pane only while the chip is on and
 * there is a forecast, the caption on Home and fullscreen, and the chips on fullscreen. With a [whatIf] source the
 * What-if chip and strip are added, and the live forecast stays as a faint reference under the simulated curve.
 */
@Composable
fun rememberForecastChartSlot(
    state: ForecastUiState,
    chip: ForecastChipControl,
    formatter: GlucoseFormatter,
    unit: DisplayUnit,
    whatIf: WhatIfSimulator? = null,
): ChartForecastSlot {
    val color = DdiaryTheme.dataColors.dataGlucose
    val surface = MaterialTheme.colorScheme.surface
    val model: WhatIfViewModel = viewModel()
    val simulationOpen = whatIf != null && model.isOpen
    val simulationLabel = stringResource(R.string.full_whatif_simulation_label)
    return remember(
        state, chip.overlayOn, chip.onOverlayChange, formatter, unit, color, surface, whatIf, simulationOpen,
    ) {
        val shown = state is ForecastUiState.Success && (chip.overlayOn || simulationOpen)
        val liveColor = if (simulationOpen) color.copy(alpha = REFERENCE_ALPHA) else color
        val live = (state as? ForecastUiState.Success)?.takeIf { shown }?.let { ForecastOverlayLayer(it, liveColor) }
        val simulation = WhatIfOverlayLayer({ model.simulated }, color, simulationLabel).takeIf { simulationOpen }
        ChartForecastSlot(
            layer = ChartLayers(listOfNotNull<ChartBackgroundLayer>(live, simulation)).takeIf { shown },
            extendMs = if (shown) FORECAST_EXTEND_MS else 0L,
            caption = { forecastCaption(state, chip.overlayOn, formatter, unit) },
            controls = { forecastControls(state, chip, whatIf, model) },
        )
    }
}
