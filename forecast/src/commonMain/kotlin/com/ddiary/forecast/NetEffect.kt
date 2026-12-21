package com.ddiary.forecast

import com.ddiary.model.BolusDose
import com.ddiary.model.CarbsOnBoard
import com.ddiary.model.InsulinActionCurve
import com.ddiary.model.MealCarbs
import com.ddiary.model.ModelVersion

private const val MS_PER_MINUTE = 60_000L

/**
 * A reading older than this before `nowMs` makes the forecast `STALE`. Evidence `hypothesis`: the 20-minute rule of
 * module spec 0012 (docs/specs/0012-forecast.md) (Public Types, `ForecastResult`), a design choice until backtested.
 */
private const val STALE_AFTER_MINUTES = 20L

/**
 * Step of the numerical integration, in minutes. Evidence `hypothesis`: a midpoint rule at one minute is far inside
 * the error of the model, see module spec 0012 (docs/specs/0012-forecast.md) rule 3.
 */
private const val INTEGRATION_STEP_MINUTES = 1L

/** Health in the order of module spec 0012 (docs/specs/0012-forecast.md): no data, stale, no parameters. */
internal fun forecastHealth(context: ForecastContext): ForecastHealth {
    val newest = context.readings.lastOrNull()
    val parameters = context.snapshot.parameters
    return when {
        newest == null -> ForecastHealth.INSUFFICIENT_DATA
        context.nowMs - newest.timeMs > STALE_AFTER_MINUTES * MS_PER_MINUTE -> ForecastHealth.STALE
        parameters.isf == null || parameters.carbFactor == null -> ForecastHealth.INSUFFICIENT_DATA
        else -> ForecastHealth.OK
    }
}

/**
 * Net glucose effect of insulin and meals in mg/dL (module spec 0012 rule 3, evidence `research`):
 * `dG/dt = -ISF * sum(units * activity) + K_carb * appearanceRate`. Basal insulin is never an input.
 */
internal class NetEffect(
    private val isf: Double,
    private val carbFactor: Double,
    private val doses: List<BolusDose>,
    private val curveFor: (String) -> InsulinActionCurve,
    private val meals: List<MealCarbs>,
) {
    private val curves = mutableMapOf<String, InsulinActionCurve>()

    /** Insulin curve versions of the doses in use, without duplicates; the UI tells a default curve by it. */
    fun curveVersions(): List<ModelVersion> = doses.map { curveOf(it.insulinId).version }.distinct()

    /** Change in mg/dL per minute at [timeMs]. */
    fun ratePerMinute(timeMs: Long): Double {
        val insulin = doses.sumOf { dose ->
            val minutes = (timeMs - dose.timeMs).toDouble() / MS_PER_MINUTE
            dose.units * curveOf(dose.insulinId).activity(minutes)
        }
        return -isf * insulin + carbFactor * CarbsOnBoard.appearanceRate(timeMs, meals)
    }

    /** Midpoint-rule integral of the rate over `[fromMs, toMs]` in mg/dL; 0 when the interval is empty. */
    fun effectBetween(fromMs: Long, toMs: Long): Double {
        val stepMs = INTEGRATION_STEP_MINUTES * MS_PER_MINUTE
        var total = 0.0
        var start = fromMs
        while (start < toMs) {
            val end = minOf(start + stepMs, toMs)
            val midpoint = start + (end - start) / 2
            total += ratePerMinute(midpoint) * (end - start).toDouble() / MS_PER_MINUTE
            start = end
        }
        return total
    }

    private fun curveOf(insulinId: String) = curves.getOrPut(insulinId) { curveFor(insulinId) }

    companion object {
        /** Null when ISF or `K_carb` is missing; this module never invents a default. */
        fun from(context: ForecastContext): NetEffect? {
            val snapshot = context.snapshot
            val isf = snapshot.parameters.isf?.value
            val carbFactor = snapshot.parameters.carbFactor?.value
            if (isf == null || carbFactor == null) return null
            val hypothetical = context.hypotheticalDoses.map { BolusDose(it.timeMs, it.units, it.insulinId) }
            val meals = context.meals.map { MealCarbs(it.timeMs, it.carbsGrams, it.speedClass.absorptionTauMinutes) }
            return NetEffect(isf, carbFactor, snapshot.bolusDoses + hypothetical, snapshot.curveFor, meals)
        }
    }
}
