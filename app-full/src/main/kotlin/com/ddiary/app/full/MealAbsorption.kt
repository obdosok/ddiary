package com.ddiary.app.full

import com.ddiary.diary.MealReading
import com.ddiary.forecast.MealSpeedClass
import com.ddiary.forecast.SpeedClassPolicy

/**
 * The one meal-to-speed-class mapping (spec 6.5, `speed-class-v1`), shared by the forecast's meals and the Home
 * COB snapshot so the tile and the forecast cannot drift. The class only picks the absorption time.
 */
internal fun speedClassOf(reading: MealReading): MealSpeedClass {
    val meal = reading.meal
    return SpeedClassPolicy.classify(
        fatGrams = meal.reportedFatGrams ?: meal.totalMacros.fatGrams,
        proteinGrams = meal.reportedProteinGrams ?: meal.totalMacros.proteinGrams,
    )
}

internal fun absorptionTauFor(reading: MealReading): Double = speedClassOf(reading).absorptionTauMinutes
