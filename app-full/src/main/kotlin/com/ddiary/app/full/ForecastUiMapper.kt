package com.ddiary.app.full

import com.ddiary.forecast.ForecastHealth
import com.ddiary.forecast.ForecastResult
import com.ddiary.forecast.InsulinCurveOrigin
import com.ddiary.ui.full.forecast.ForecastUiPoint
import com.ddiary.ui.full.forecast.ForecastUiState

// The default curve lasts 300 minutes (module spec 0011 Behavior 5, D308).
private const val DEFAULT_INSULIN_CURVE_HOURS = 5

/** Maps the provider state to the chart state: loading shows nothing, a failed run "unavailable" (UI spec 0016). */
internal fun ForecastState.toForecastUiState(): ForecastUiState = when (this) {
    ForecastState.Loading -> ForecastUiState.Hidden
    ForecastState.Failed -> ForecastUiState.Unavailable
    is ForecastState.Ready -> result.toForecastUiState()
}

/** Maps one engine result (live or What-if) to the chart state. */
internal fun ForecastResult.toForecastUiState(): ForecastUiState = when (health) {
    ForecastHealth.INSUFFICIENT_DATA -> ForecastUiState.InsufficientData
    ForecastHealth.STALE -> ForecastUiState.Stale(minutes = basis.newestReadingAgeMinutes)
    ForecastHealth.OK -> if (points.isEmpty()) {
        ForecastUiState.Hidden
    } else {
        ForecastUiState.Success(
            points = points.map { ForecastUiPoint(it.timeMs, it.mgDl, it.lowMgDl, it.highMgDl) },
            modelId = modelId,
            modelVersion = modelVersion,
            lowConfidenceFromMinutes = lowConfidenceFromMinutes,
            defaultInsulinCurveHours = DEFAULT_INSULIN_CURVE_HOURS.takeIf {
                basis.curveOrigin == InsulinCurveOrigin.DEFAULT
            },
        )
    }
}
