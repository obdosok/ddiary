package com.ddiary.forecast

import com.ddiary.model.TimedMeal

private const val GRID_MINUTES = 5

/** Predicts [value] on the whole 5-minute grid to the context's horizon; STALE when [health] says so. */
class ConstantEngine(private val value: Double, private val health: ForecastHealth = ForecastHealth.OK) :
    GlucoseForecastEngine {
    override val modelId = "constant"
    override val modelVersion = 1

    override fun forecast(context: ForecastContext): ForecastResult {
        val points = if (health != ForecastHealth.OK) emptyList() else
            (1..context.horizonMinutes / GRID_MINUTES).map {
                ForecastPoint(context.nowMs + it * GRID_MINUTES * MINUTE_MS, value, value - 1, value + 1)
            }
        return ForecastResult(points, modelId, modelVersion, emptyList(), health, null, NO_BASIS)
    }
}

internal fun backtestCase(
    nowMs: Long = NOW_MS,
    currentMgDl: Double = 100.0,
    actual: Map<Int, Double> = emptyMap(),
    meals: List<TimedMeal> = emptyList(),
) = BacktestCase(
    ForecastContext(
        nowMs,
        listOf(ForecastReading(nowMs, currentMgDl)),
        emptySnapshot.copy(timeMs = nowMs).withMeals(meals),
    ),
    actual.entries.sortedBy { it.key }.map { ForecastReading(nowMs + it.key * MINUTE_MS, it.value) },
)
