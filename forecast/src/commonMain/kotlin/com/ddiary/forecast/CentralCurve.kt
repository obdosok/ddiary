package com.ddiary.forecast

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

/**
 * Central forecast values on the 5-minute grid from now through the horizon: a running sum of 5-minute changes, each
 * blending the trend with the net effect (docs/specs/0012-forecast.md rule 5).
 */
internal object CentralCurve {
    fun build(context: ForecastContext, net: NetEffect, start: ForecastStart): List<Double> {
        // The bounds clamp only the drawn value: clamping the running value would invent movement on the way back.
        var running = start.valueMgDl
        var previousMs = context.nowMs
        return (0..context.horizonMinutes / GRID_STEP_MINUTES).map { step ->
            if (step > 0) {
                val timeMs = context.nowMs + step * GRID_STEP_MINUTES * MS_PER_MINUTE
                val weight = momentumWeight((2 * step - 1) * GRID_STEP_MINUTES / 2.0)
                running += weight * start.ratePerMinute * GRID_STEP_MINUTES +
                    (1.0 - weight) * net.effectBetween(previousMs, timeMs)
                previousMs = timeMs
            }
            running.coerceIn(MIN_FORECAST_MG_DL, MAX_FORECAST_MG_DL)
        }
    }

    fun momentumWeight(minutes: Double): Double = when {
        minutes <= MOMENTUM_FULL_UNTIL_MINUTES -> 1.0
        minutes >= MOMENTUM_ZERO_AT_MINUTES -> 0.0
        else -> (MOMENTUM_ZERO_AT_MINUTES - minutes) / (MOMENTUM_ZERO_AT_MINUTES - MOMENTUM_FULL_UNTIL_MINUTES)
    }
}
