package com.ddiary.forecast

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.model.InsulinActionCurve
import com.ddiary.model.MealAbsorption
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

/** The former SLOW threshold of fat-protein kcal; a totals-only meal at it is half absorbed at about 176 min. */
internal const val FORMER_SLOW_KCAL = 200.0

/** A meal with totals only through the model's policy; [fatProteinKcal] is put on it as fat. Synthetic. */
internal fun totalsMeal(timeMs: Long, carbs: Double, fatProteinKcal: Double = 0.0): ForecastMeal =
    componentMeal(timeMs, emptyList(), Macronutrients(carbs, 0.0, fatProteinKcal / 9.0))

/** A meal of [components] through the model's policy; its totals are the components' sum. */
internal fun componentMeal(
    timeMs: Long,
    components: List<MealComponent>,
    totals: Macronutrients = Macronutrients(
        components.sumOf { it.totalMacros.carbsGrams },
        components.sumOf { it.totalMacros.proteinGrams },
        components.sumOf { it.totalMacros.fatGrams },
    ),
) = ForecastMeal(timeMs, MealAbsorption.partsOf(timeMs, components, totals), MealAbsorption.fatProteinKcal(totals))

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
