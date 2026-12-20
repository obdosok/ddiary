package com.ddiary.ui.full.forecast

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.extension.ChartForecastSlot
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.theme.DdiaryTheme

private const val FORECAST_EXTEND_MS = 3 * 3_600_000L

/**
 * Builds the chart forecast slot for [state] (UI spec 0016): the layer and the pane only while the chip is on and
 * there is a forecast, the caption on Home and fullscreen, and the chip on fullscreen.
 */
@Composable
fun rememberForecastChartSlot(
    state: ForecastUiState,
    chip: ForecastChipControl,
    formatter: GlucoseFormatter,
    unit: DisplayUnit,
): ChartForecastSlot {
    val color = DdiaryTheme.dataColors.dataGlucose
    val surface = MaterialTheme.colorScheme.surface
    return remember(state, chip.overlayOn, chip.onOverlayChange, formatter, unit, color, surface) {
        val shown = chip.overlayOn && state is ForecastUiState.Success
        ChartForecastSlot(
            layer = (state as? ForecastUiState.Success)?.takeIf { shown }?.let { ForecastOverlayLayer(it, color) },
            extendMs = if (shown) FORECAST_EXTEND_MS else 0L,
            caption = { forecastCaption(state, chip.overlayOn, formatter, unit) },
            controls = { forecastChip(state, chip) },
        )
    }
}
