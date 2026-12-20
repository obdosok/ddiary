package com.ddiary.ui.full.forecast

import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale

internal const val FORECAST_NOW_MS = 1_800_000_000_000L
internal const val FORECAST_STEP_MS = 300_000L

internal val forecastFormatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))

/** 37 steps of five minutes from now (three hours), flat at [mgDl] with a band widening by one mg/dL per step. */
internal fun forecastPoints(mgDl: Double = 100.0, steps: Int = 36): List<ForecastUiPoint> =
    (0..steps).map { ForecastUiPoint(FORECAST_NOW_MS + it * FORECAST_STEP_MS, mgDl, mgDl - it, mgDl + it) }

internal fun forecastSuccess(
    curveHours: Int? = 5,
    lowConfidenceFromMinutes: Int? = 120,
    points: List<ForecastUiPoint> = forecastPoints(),
) = ForecastUiState.Success(
    points = points,
    modelId = "baseline",
    modelVersion = 1,
    lowConfidenceFromMinutes = lowConfidenceFromMinutes,
    defaultInsulinCurveHours = curveHours,
)
