package com.ddiary.platform.watch

import com.ddiary.common.Clock
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import com.ddiary.domain.insulin.InsulinCategory
import java.util.Locale
import kotlinx.coroutines.flow.first

internal const val BOLUS_WINDOW_MS = 150 * 60_000L
internal const val MEAL_WINDOW_MS = 3 * 60 * 60_000L

/** Level A `treatment` content, what the diary holds (spec 8.2); an absent part omits its fields. */
data class WatchTreatment(val bolus: WatchBolus? = null, val meal: WatchMeal? = null) {
    companion object {
        val NONE = WatchTreatment()
    }
}

/** Reads the last bolus and meal through `:diary` ports only, once per request (spec 8.2, D251). */
fun watchTreatments(
    insulin: InsulinRangeReadRepository,
    meals: MealRepository,
    clock: Clock,
): suspend () -> WatchTreatment = {
    val now = clock.nowUtcEpochMs()
    selectTreatment(
        insulin.observeDosesBetween(now - BOLUS_WINDOW_MS, now + 1).first(),
        meals.observeMealsBetween(now - MEAL_WINDOW_MS, now + 1).first(),
        now,
    )
}

internal fun selectTreatment(doses: List<InsulinRecord>, meals: List<MealReading>, nowMs: Long): WatchTreatment {
    val bolus = doses
        .filter {
            it.category == InsulinCategory.BOLUS && !it.isAirShot && it.eventTime.utcEpochMs >= nowMs - BOLUS_WINDOW_MS
        }
        .maxByOrNull { it.eventTime.utcEpochMs }
    val meal = meals
        .filter { (it.meal.carbsGrams ?: 0.0) > 0.0 && it.eventTime.utcEpochMs >= nowMs - MEAL_WINDOW_MS }
        .maxByOrNull { it.eventTime.utcEpochMs }
    return WatchTreatment(
        bolus = bolus?.let { WatchBolus(it.dose.units, it.eventTime.utcEpochMs) },
        meal = meal?.let {
            WatchMeal(String.format(Locale.ENGLISH, "%.0f g", it.meal.carbsGrams), it.eventTime.utcEpochMs)
        },
    )
}
