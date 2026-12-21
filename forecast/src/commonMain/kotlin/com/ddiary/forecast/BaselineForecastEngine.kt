package com.ddiary.forecast

import com.ddiary.model.CarbsOnBoard
import com.ddiary.model.MealAbsorption
import com.ddiary.model.ModelVersion

private const val MS_PER_MINUTE = 60_000L

private const val MODEL_ID = "baseline-physiological"
private const val MODEL_VERSION = 1

/** Low confidence from this horizon, minutes. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 6. */
private const val LOW_CONFIDENCE_FROM_MINUTES = 120

/** Band factor for a slow meal. Evidence `hypothesis` (research 0011): docs/specs/0012-forecast.md rule 6. */
private const val SLOW_MEAL_WIDENING = 1.25

/** Band factor for a high newest reading. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 6. */
private const val HIGH_READING_WIDENING = 1.25

/** Reading above which the band widens, mg/dL. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 6. */
private const val HIGH_READING_MG_DL = 300.0

/** A slow meal this far back widens the band, hours. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 6. */
private const val SLOW_MEAL_LOOKBACK_HOURS = 4L

private const val MINUTES_PER_HOUR = 60L

/**
 * The first forecast engine: net effect of insulin and meals with Kalman-smoothed start, momentum blend and
 * retrospective correction, and an empirical error band (docs/specs/0012-forecast.md rules 3, 5-8, ADR 0014).
 * Returns no dose, no dose time and no action; equal contexts give equal results.
 */
class BaselineForecastEngine(private val bandTable: BandTable = BandTable.population) : GlucoseForecastEngine {
    override val modelId = MODEL_ID
    override val modelVersion = MODEL_VERSION

    override fun forecast(context: ForecastContext): ForecastResult {
        val health = forecastHealth(context)
        val net = NetEffect.from(context)
        val start = ReadingSmoother.smooth(context.readings, context.nowMs)
        if (health == ForecastHealth.OK && net != null && start != null) {
            val central = CentralCurve.build(context, net, start)
            val versions = knownVersions(context) + CarbsOnBoard.version + MealAbsorption.version +
                net.curveVersions() + bandTable.version
            return result(context, points(context, central), versions.distinct(), ForecastHealth.OK)
        }
        val reason = if (health == ForecastHealth.OK) ForecastHealth.INSUFFICIENT_DATA else health
        return result(context, emptyList(), knownVersions(context), reason)
    }

    private fun points(context: ForecastContext, central: List<Double>): List<ForecastPoint> {
        val widening = widening(context)
        return central.mapIndexed { step, value ->
            val minutes = step * GRID_STEP_MINUTES
            val errors = bandTable.errorsAt(minutes.toDouble())
            ForecastPoint(
                context.nowMs + minutes * MS_PER_MINUTE,
                value,
                (value + errors.lowError * widening).coerceIn(MIN_FORECAST_MG_DL, MAX_FORECAST_MG_DL),
                (value + errors.highError * widening).coerceIn(MIN_FORECAST_MG_DL, MAX_FORECAST_MG_DL),
            )
        }
    }

    private fun widening(context: ForecastContext): Double {
        val from = context.nowMs - SLOW_MEAL_LOOKBACK_HOURS * MINUTES_PER_HOUR * MS_PER_MINUTE
        val until = context.nowMs + context.horizonMinutes * MS_PER_MINUTE
        val slowMeal = context.meals.any { it.timeMs in from..until && it.isSlow() }
        val high = (context.readings.lastOrNull()?.mgDl ?: 0.0) > HIGH_READING_MG_DL
        return (if (slowMeal) SLOW_MEAL_WIDENING else 1.0) * (if (high) HIGH_READING_WIDENING else 1.0)
    }

    private fun knownVersions(context: ForecastContext): List<ModelVersion> {
        val parameters = context.snapshot.parameters
        return listOfNotNull(parameters.isf?.version, parameters.carbFactor?.version)
    }

    private fun result(
        context: ForecastContext,
        points: List<ForecastPoint>,
        versions: List<ModelVersion>,
        health: ForecastHealth,
    ) = ForecastResult(
        points, modelId, modelVersion, versions, health, LOW_CONFIDENCE_FROM_MINUTES, forecastBasis(context),
    )
}
