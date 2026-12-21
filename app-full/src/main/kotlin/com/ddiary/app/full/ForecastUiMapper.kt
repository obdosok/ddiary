package com.ddiary.app.full

import com.ddiary.forecast.ForecastHealth
import com.ddiary.forecast.ForecastResult
import com.ddiary.ui.full.forecast.ForecastUiPoint
import com.ddiary.ui.full.forecast.ForecastUiState

// The default curve lasts 300 minutes (module spec 0011 Behavior 5, D308); the engine result does not yet say
// whether the curve is the default (module spec 0012 rule 8), so the caveat stays on until it does.
private const val DEFAULT_INSULIN_CURVE_HOURS = 5

/** Maps the latest provider result to the chart state; `null` is loading or a failed run (UI spec 0016 section 3). */
internal fun ForecastResult?.toForecastUiState(): ForecastUiState = when (this?.health) {
    null -> ForecastUiState.Hidden
    ForecastHealth.INSUFFICIENT_DATA -> ForecastUiState.InsufficientData
    // The result carries no reading age, so the text says "more than 20 min".
    ForecastHealth.STALE -> ForecastUiState.Stale(minutes = null)
    ForecastHealth.OK -> if (points.isEmpty()) {
        ForecastUiState.Hidden
    } else {
        ForecastUiState.Success(
            points = points.map { ForecastUiPoint(it.timeMs, it.mgDl, it.lowMgDl, it.highMgDl) },
            modelId = modelId,
            modelVersion = modelVersion,
            lowConfidenceFromMinutes = lowConfidenceFromMinutes,
            defaultInsulinCurveHours = DEFAULT_INSULIN_CURVE_HOURS,
        )
    }
}
