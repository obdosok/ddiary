package com.ddiary.forecast

import kotlin.math.abs

private const val MS_PER_MINUTE = 60_000L

/** Horizons reported, minutes. Evidence `hypothesis`; the set follows research 0012 Part B, spec 0012 rule 10. */
private const val HORIZON_STEP_MINUTES = 30
private const val HORIZON_COUNT = 8
internal val BACKTEST_HORIZONS_MINUTES = List(HORIZON_COUNT) { (it + 1) * HORIZON_STEP_MINUTES }

/** Largest distance between a horizon and the actual reading used for it. Evidence `hypothesis`. */
private const val ACTUAL_TOLERANCE_MS = 5 * MS_PER_MINUTE

/** Meals this far before the origin set the group of a case. Evidence `hypothesis`; research 0011 absorption span. */
private const val MEAL_WINDOW_MS = 4 * 60 * MS_PER_MINUTE

private data class Sample(
    val group: BacktestGroup,
    val horizonMinutes: Int,
    val engine: Double,
    val baseline: Double,
    val inBand: Boolean,
)

/** Rolling-origin replay of an engine against the repeat-the-current-value baseline (spec 0012 rule 10). */
object ForecastBacktest {
    fun run(engine: GlucoseForecastEngine, cases: List<BacktestCase>): BacktestReport {
        val samples = mutableListOf<Sample>()
        var skipped = 0
        for (case in cases) {
            val caseSamples = samplesOf(engine, case)
            if (caseSamples == null) skipped++ else samples += caseSamples
        }
        return BacktestReport(cases.size - skipped, skipped, aggregate(samples))
    }

    private fun samplesOf(engine: GlucoseForecastEngine, case: BacktestCase): List<Sample>? {
        val current = case.context.readings.lastOrNull()?.mgDl
        val result = engine.forecast(case.context)
        return if (current == null || result.health != ForecastHealth.OK) null else samples(case, result, current)
    }

    private fun samples(case: BacktestCase, result: ForecastResult, current: Double): List<Sample> {
        val predictions = result.points.associateBy { it.timeMs }
        val group = mealGroup(case.context)
        return BACKTEST_HORIZONS_MINUTES.mapNotNull { horizon ->
            val target = case.context.nowMs + horizon * MS_PER_MINUTE
            val predicted = predictions[target]
            val actual = nearestActual(case.actual, target)
            if (predicted == null || actual == null) {
                null
            } else {
                val inBand = actual in predicted.lowMgDl..predicted.highMgDl
                Sample(group, horizon, predicted.mgDl - actual, current - actual, inBand)
            }
        }
    }

    private fun nearestActual(actual: List<ForecastReading>, target: Long): Double? =
        actual.filter { abs(it.timeMs - target) <= ACTUAL_TOLERANCE_MS }.minByOrNull { abs(it.timeMs - target) }?.mgDl

    private fun mealGroup(context: ForecastContext): BacktestGroup {
        val recent = context.meals.filter { it.timeMs in context.nowMs - MEAL_WINDOW_MS..context.nowMs }
        return when {
            recent.any { it.speedClass == MealSpeedClass.SLOW } -> BacktestGroup.SLOW
            recent.isNotEmpty() -> BacktestGroup.FAST
            else -> BacktestGroup.NO_MEAL
        }
    }

    private fun aggregate(samples: List<Sample>): Map<BacktestGroup, List<HorizonStats>> =
        BacktestGroup.entries.associateWith { group ->
            val inGroup = if (group == BacktestGroup.ALL) samples else samples.filter { it.group == group }
            BACKTEST_HORIZONS_MINUTES.mapNotNull { h -> horizonStats(h, inGroup.filter { it.horizonMinutes == h }) }
        }

    private fun horizonStats(horizon: Int, samples: List<Sample>): HorizonStats? =
        if (samples.isEmpty()) {
            null
        } else {
            HorizonStats(
                horizon,
                ErrorStats.of(samples.map { it.engine }),
                ErrorStats.of(samples.map { it.baseline }),
                samples.count { it.inBand }.toDouble() / samples.size,
            )
        }
}
