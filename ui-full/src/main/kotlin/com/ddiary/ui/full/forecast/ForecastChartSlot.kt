package com.ddiary.ui.full.forecast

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

private const val FORECAST_EXTEND_MS = 4 * 3_600_000L
private const val REFERENCE_ALPHA = 0.35f

/**
 * Builds the chart forecast slot for [state] (UI spec 0016): on fullscreen the layer and its headroom only while the
 * Forecast chip is on and there is a forecast, with the caption and the chip. Its [ChartForecastSlot.home] variant is
 * what the Home card draws: always on while there is a forecast, with the caption and, given a [whatIf] source, the
 * What-if control at the start of the icon row. A simulated curve goes over the live forecast, which stays as a faint
 * reference while the value is above 0.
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
    val model: WhatIfViewModel = viewModel()
    val simulating = whatIf != null && model.step > 0
    val simulationLabel = stringResource(R.string.full_whatif_simulation_label)
    return remember(state, chip.overlayOn, chip.onOverlayChange, formatter, unit, color, whatIf, simulating) {
        val success = state as? ForecastUiState.Success
        val liveColor = if (simulating) color.copy(alpha = REFERENCE_ALPHA) else color
        val simulation = whatIf?.let {
            WhatIfOverlayLayer({ model.simulated.takeIf { model.step > 0 } }, color, simulationLabel)
        }
        val home = ChartForecastSlot(
            layer = homeLayer(success?.let { ForecastOverlayLayer(it, liveColor) }, simulation),
            extendMs = if (success != null) FORECAST_EXTEND_MS else 0L,
            caption = { forecastCaption(state, true, formatter, unit) },
            iconRowControl = whatIf?.let { source -> { whatIfControl(state, source, model) } },
        )
        val shown = success != null && chip.overlayOn
        ChartForecastSlot(
            layer = success?.let { ForecastOverlayLayer(it, color) }.takeIf { shown },
            extendMs = if (shown) FORECAST_EXTEND_MS else 0L,
            caption = { forecastCaption(state, chip.overlayOn, formatter, unit) },
            controls = { forecastChip(state, chip) },
            home = home,
        )
    }
}

private fun homeLayer(live: ChartBackgroundLayer?, simulation: ChartBackgroundLayer?): ChartBackgroundLayer? =
    live?.let { ChartLayers(listOfNotNull(it, simulation)) }
