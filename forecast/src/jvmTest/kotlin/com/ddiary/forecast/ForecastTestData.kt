package com.ddiary.forecast

import com.ddiary.model.InsulinActionCurve
import com.ddiary.model.ModelParameterSet
import com.ddiary.model.ModelSnapshot
import com.ddiary.model.ModelVersion

internal const val NOW_MS = 1_800_000_000_000L
internal const val MINUTE_MS = 60_000L

private object FlatCurve : InsulinActionCurve {
    override val version = ModelVersion("test-curve", 1)
    override fun activity(minutesSinceDose: Double) = 0.0
    override fun remaining(minutesSinceDose: Double) = 0.0
}

internal val emptySnapshot = ModelSnapshot(NOW_MS, ModelParameterSet(null, null), { FlatCurve }, emptyList(), 0.0, 0.0)

internal fun context(
    readings: List<ForecastReading> = listOf(ForecastReading(NOW_MS - 5 * MINUTE_MS, 120.0)),
    horizonMinutes: Int = 60,
    extras: Map<String, Double> = emptyMap(),
) = ForecastContext(NOW_MS, readings, emptySnapshot, emptyList(), horizonMinutes = horizonMinutes, extras = extras)

internal val NO_BASIS = ForecastBasis(InsulinCurveOrigin.DEFAULT, null)

internal fun point(timeMs: Long, mgDl: Double = 100.0) = ForecastPoint(timeMs, mgDl, mgDl - 10, mgDl + 10)

internal fun result(
    points: List<ForecastPoint> = emptyList(),
    health: ForecastHealth = ForecastHealth.INSUFFICIENT_DATA,
    modelId: String = "m",
    modelVersion: Int = 1,
    lowConfidenceFromMinutes: Int? = null,
) = ForecastResult(points, modelId, modelVersion, emptyList(), health, lowConfidenceFromMinutes, NO_BASIS)
