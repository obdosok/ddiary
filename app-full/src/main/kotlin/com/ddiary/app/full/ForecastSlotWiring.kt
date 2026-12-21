package com.ddiary.app.full

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.extension.ChartForecastSlot
import com.ddiary.ui.full.forecast.ForecastChipControl
import com.ddiary.ui.full.forecast.rememberForecastChartSlot
import java.util.Locale

/** Collects the provider's forecast and the remembered chip into the chart forecast slot (T10.67). */
@Composable
internal fun rememberForecastSlot(
    application: DdiaryApplication,
    resources: Resources,
    locale: Locale,
    displayUnit: DisplayUnit,
): ChartForecastSlot {
    val forecastState by application.forecast.forecast.collectAsStateWithLifecycle()
    val overlayOn by application.forecastOverlaySetting.enabled.collectAsStateWithLifecycle()
    val setting = application.forecastOverlaySetting
    val state = remember(forecastState) { forecastState.toForecastUiState() }
    val formatter = remember(resources, locale) { glucoseFormatter(resources, locale) }
    val chip = remember(overlayOn, setting) { ForecastChipControl(overlayOn, setting::set) }
    val whatIf = remember(application.forecast) { application.forecast.whatIfSimulator() }
    return rememberForecastChartSlot(state, chip, formatter, displayUnit, whatIf)
}
