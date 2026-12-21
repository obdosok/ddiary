package com.ddiary.forecast

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.model.InsulinActionCurve
import com.ddiary.model.MealTimeline
import com.ddiary.model.ModelParameterSet
import com.ddiary.model.ModelSnapshot
import com.ddiary.model.ModelVersion
import com.ddiary.model.TimedMeal
import com.ddiary.domain.meal.MealRecord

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
) = ForecastContext(NOW_MS, readings, emptySnapshot, horizonMinutes = horizonMinutes, extras = extras)

internal val NO_BASIS = ForecastBasis(InsulinCurveOrigin.DEFAULT, null)

internal fun point(timeMs: Long, mgDl: Double = 100.0) = ForecastPoint(timeMs, mgDl, mgDl - 10, mgDl + 10)

internal fun result(
    points: List<ForecastPoint> = emptyList(),
    health: ForecastHealth = ForecastHealth.INSUFFICIENT_DATA,
    modelId: String = "m",
    modelVersion: Int = 1,
    lowConfidenceFromMinutes: Int? = null,
) = ForecastResult(points, modelId, modelVersion, emptyList(), health, lowConfidenceFromMinutes, NO_BASIS)

/** The former SLOW threshold of fat-protein kcal; a totals-only meal at it is half absorbed at about 176 min. */
internal const val FORMER_SLOW_KCAL = 200.0

/** A meal with totals only; [fatProteinKcal] is put on it as fat (9 kcal per g). Synthetic. */
internal fun totalsMeal(timeMs: Long, carbs: Double, fatProteinKcal: Double = 0.0) = TimedMeal(
    timeMs,
    MealRecord(
        text = "meal",
        components = emptyList(),
        reportedCarbsGrams = carbs,
        reportedFatGrams = fatProteinKcal / 9.0,
    ),
)

/** A meal of [components]. */
internal fun componentMeal(timeMs: Long, components: List<MealComponent>) =
    TimedMeal(timeMs, MealRecord(text = "meal", components = components))

/** [this] with the carb appearance and timings of [meals] as the snapshot service builds them (no glucose). */
internal fun ModelSnapshot.withMeals(meals: List<TimedMeal>): ModelSnapshot {
    val timeline = MealTimeline.of(meals, emptyList(), timeMs + MEAL_HORIZON_MINUTES * MINUTE_MS)
    return copy(
        cobGrams = timeline.appearance.onBoardAt(timeMs),
        carbAppearance = timeline.appearance,
        mealTimings = timeline.timings,
    )
}

private const val MEAL_HORIZON_MINUTES = 240L

/** One synthetic component; [fatProteinKcal] is put on it as fat (9 kcal per g). */
internal fun mealPart(carbs: Double, texture: MealTexture?, sugarsShare: Double?, fatProteinKcal: Double = 0.0) =
    MealComponent(
        name = "component",
        naturalUnit = NaturalUnit.PORTION,
        unitCount = 1.0,
        macrosPerUnit = Macronutrients(carbs, proteinGrams = 0.0, fatGrams = fatProteinKcal / 9.0),
        texture = texture,
        sugarsShare = sugarsShare,
    )
