package com.ddiary.ui.screen.composer

import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MealRecord

internal const val IMPORTED_MEAL_ID = "imported-1"

internal fun importedMeal(
    text: String = "Beet soup",
    carbs: Double? = 41.0,
    protein: Double? = 12.5,
    fat: Double? = null,
    time: EventTime = EventTime(epochMs(2026, 12, 14, 12, 30), utcOffsetSeconds = 0),
): MealReading = MealReading(
    id = IMPORTED_MEAL_ID,
    meal = MealRecord(
        text = text,
        components = emptyList(),
        reportedCarbsGrams = carbs,
        reportedProteinGrams = protein,
        reportedFatGrams = fat,
        source = SourceId.LOCAL_COMPANION,
    ),
    eventTime = time,
    externalId = "ext-1",
    updatedAtMs = 5L,
    sourceRevision = 1L,
)
