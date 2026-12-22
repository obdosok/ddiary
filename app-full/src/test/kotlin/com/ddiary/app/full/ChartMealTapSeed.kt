package com.ddiary.app.full

import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MealRecord
import kotlinx.coroutines.runBlocking

internal const val MANUAL_MEAL_ID = "meal-manual"
internal const val IMPORTED_MEAL_ID = "meal-imported"

/** A manual and an imported meal the chart shows, for the marker tap tests (T10.82). */
internal fun ShellFakeMealRepository.seedChartMeals(nowMs: Long) = runBlocking {
    insertManual(chartMeal(MANUAL_MEAL_ID, "Pasta", SourceId.MANUAL, nowMs - HOUR_MS * 3))
    insertManual(chartMeal(IMPORTED_MEAL_ID, "Soup", SourceId.LOCAL_COMPANION, nowMs - HOUR_MS))
}

private const val HOUR_MS = 3_600_000L

private fun chartMeal(id: String, text: String, source: SourceId, utcMs: Long) = MealReading(
    id = id,
    meal = MealRecord(
        text = text,
        components = emptyList(),
        reportedCarbsGrams = 40.0.takeIf { source != SourceId.MANUAL },
        source = source,
    ),
    eventTime = EventTime(utcMs, 0),
    externalId = id.takeIf { source != SourceId.MANUAL },
    updatedAtMs = utcMs,
    sourceRevision = 1L.takeIf { source != SourceId.MANUAL },
)
