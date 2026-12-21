package com.ddiary.forecast.cli

import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.forecast.BacktestCase
import com.ddiary.forecast.ForecastContext
import com.ddiary.forecast.ForecastMeal
import com.ddiary.forecast.ForecastReading
import com.ddiary.forecast.SpeedClassPolicy
import com.ddiary.model.BolusDose
import com.ddiary.model.CarbsOnBoard
import com.ddiary.model.DefaultInsulinCurves
import com.ddiary.model.InsulinOnBoard
import com.ddiary.model.MealCarbs
import com.ddiary.model.ModelParameterSet
import com.ddiary.model.ModelSnapshot
import com.ddiary.model.ModelVersion
import com.ddiary.model.ParameterOrigin
import com.ddiary.model.ParameterValue

private const val MS_PER_MINUTE = 60_000L

/** Readings this far before an origin feed the context; at least one is needed. Evidence `hypothesis`. */
private const val LOOKBACK_READINGS_MINUTES = 60L

/** Meals and doses this far before an origin feed the context. Evidence `hypothesis`: docs/specs/0012-forecast.md. */
private const val LOOKBACK_EVENTS_MINUTES = 360L

/** Readings this far after an origin are its actual; at least one is needed. */
private const val FORECAST_HORIZON_MINUTES = 240L

/** Builds one replay case per grid origin from exported rows; no case ever sees a reading after its origin. */
class CaseBuilder(
    private val readings: List<ForecastReading>,
    private val meals: List<MealRow>,
    private val doses: List<BolusDose>,
    private val model: ManualModel,
) {
    private val manual = ModelVersion("manual", 1)
    private val parameters = ModelParameterSet(
        ParameterValue(model.isf, ParameterOrigin.MANUAL, manual),
        ParameterValue(model.carbFactor, ParameterOrigin.MANUAL, manual),
    )

    fun build(stepMinutes: Int): BuiltCases {
        require(stepMinutes >= 1) { "stepMinutes must be at least 1" }
        if (readings.isEmpty()) return BuiltCases(emptyList(), 0)
        val last = readings.last().timeMs
        val cases = mutableListOf<BacktestCase>()
        var skipped = 0
        var origin = readings.first().timeMs
        while (origin <= last) {
            val case = caseAt(origin)
            if (case == null) skipped++ else cases += case
            origin += stepMinutes * MS_PER_MINUTE
        }
        return BuiltCases(cases, skipped)
    }

    private fun caseAt(origin: Long): BacktestCase? {
        val before = window(origin - LOOKBACK_READINGS_MINUTES * MS_PER_MINUTE, origin)
        val after = window(origin + 1, origin + FORECAST_HORIZON_MINUTES * MS_PER_MINUTE)
        if (before.isEmpty() || after.isEmpty()) return null
        val since = origin - LOOKBACK_EVENTS_MINUTES * MS_PER_MINUTE
        val recentMeals = meals.filter { it.timeMs in since..origin && it.carbsGrams > 0.0 }
        val recentDoses = doses.filter { it.timeMs in since..origin }
        val forecastMeals = recentMeals.map { ForecastMeal(it.timeMs, it.carbsGrams, speedClassOf(it)) }
        val carbs = forecastMeals.map { MealCarbs(it.timeMs, it.carbsGrams, it.speedClass.absorptionTauMinutes) }
        val curveFor = { id: String -> model.curve ?: DefaultInsulinCurves.forCatalogId(id, InsulinCategory.BOLUS) }
        val snapshot = ModelSnapshot(
            origin, parameters, curveFor, recentDoses,
            InsulinOnBoard.at(origin, recentDoses, curveFor), CarbsOnBoard.at(origin, carbs),
        )
        return BacktestCase(ForecastContext(origin, before, snapshot, forecastMeals), after)
    }

    /** Readings with a time in `from..to`; [readings] are sorted, so the bounds are found by bisection. */
    private fun window(from: Long, to: Long): List<ForecastReading> =
        readings.subList(firstIndexAfter(from - 1), firstIndexAfter(to))

    private fun firstIndexAfter(timeMs: Long): Int {
        var low = 0
        var high = readings.size
        while (low < high) {
            val middle = (low + high) / 2
            if (readings[middle].timeMs <= timeMs) low = middle + 1 else high = middle
        }
        return low
    }

    private fun speedClassOf(meal: MealRow) = SpeedClassPolicy.classify(meal.fatGrams, meal.proteinGrams)
}
