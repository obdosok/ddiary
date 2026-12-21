package com.ddiary.forecast

import kotlin.math.abs

private const val MS_PER_MINUTE = 60_000L

/** Grid step of the forecast, minutes. Evidence `research`: docs/specs/0012-forecast.md (`ForecastResult`). */
internal const val GRID_STEP_MINUTES = 5

/** Below this a forecast has no meaning, mg/dL. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 5. */
internal const val MIN_FORECAST_MG_DL = 20.0

/** Upper bound of a forecast value, mg/dL. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 5. */
internal const val MAX_FORECAST_MG_DL = 600.0

/** Momentum keeps full weight up to here, minutes. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 5. */
private const val MOMENTUM_FULL_UNTIL_MINUTES = 5.0

/** Momentum weight reaches 0 here, minutes. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 5. */
private const val MOMENTUM_ZERO_AT_MINUTES = 20.0

/** Age of the reading the model's own past forecast is checked against, minutes. Evidence `hypothesis`: rule 5. */
private const val RESIDUAL_LOOKBACK_MINUTES = 30L

/** How far from the lookback age that reading may lie, minutes. Evidence `hypothesis`: rule 5. */
private const val RESIDUAL_TOLERANCE_MINUTES = 5L

/** The retrospective correction fades linearly to 0 here, minutes. Evidence `hypothesis`: rule 5. */
private const val RESIDUAL_FADE_MINUTES = 60.0

/** Largest retrospective correction, mg/dL. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 5. */
private const val MAX_RESIDUAL_MG_DL = 40.0

/**
 * Central forecast values on the 5-minute grid from now through the horizon, momentum blended into the net effect
 * with a retrospective correction (docs/specs/0012-forecast.md rule 5). No slope-change cap until T09.12 calibrates it.
 */
internal object CentralCurve {
    fun build(context: ForecastContext, net: NetEffect, start: SmoothedStart): List<Double> {
        val residual = residual(context, net, start)
        var effect = 0.0
        var previousMs = context.nowMs
        return (0..context.horizonMinutes / GRID_STEP_MINUTES).map { step ->
            val minutes = (step * GRID_STEP_MINUTES).toDouble()
            val timeMs = context.nowMs + step * GRID_STEP_MINUTES * MS_PER_MINUTE
            effect += net.effectBetween(previousMs, timeMs)
            previousMs = timeMs
            val momentum = momentumWeight(minutes)
            val correction = residual * maxOf(0.0, 1.0 - minutes / RESIDUAL_FADE_MINUTES)
            val value = start.valueMgDl + momentum * start.ratePerMinute * minutes +
                (1.0 - momentum) * (effect + correction)
            value.coerceIn(MIN_FORECAST_MG_DL, MAX_FORECAST_MG_DL)
        }
    }

    fun momentumWeight(minutes: Double): Double = when {
        minutes <= MOMENTUM_FULL_UNTIL_MINUTES -> 1.0
        minutes >= MOMENTUM_ZERO_AT_MINUTES -> 0.0
        else -> (MOMENTUM_ZERO_AT_MINUTES - minutes) / (MOMENTUM_ZERO_AT_MINUTES - MOMENTUM_FULL_UNTIL_MINUTES)
    }

    /** Observed minus the model's own past forecast over the last 30 minutes; 0 without a reading near that age. */
    fun residual(context: ForecastContext, net: NetEffect, start: SmoothedStart): Double {
        val thenMs = context.nowMs - RESIDUAL_LOOKBACK_MINUTES * MS_PER_MINUTE
        val past = context.readings
            .filter { abs(it.timeMs - thenMs) <= RESIDUAL_TOLERANCE_MINUTES * MS_PER_MINUTE }
            .minByOrNull { abs(it.timeMs - thenMs) }
        if (past == null) return 0.0
        val predicted = past.mgDl + net.effectBetween(thenMs, context.nowMs)
        return (start.valueMgDl - predicted).coerceIn(-MAX_RESIDUAL_MG_DL, MAX_RESIDUAL_MG_DL)
    }
}
