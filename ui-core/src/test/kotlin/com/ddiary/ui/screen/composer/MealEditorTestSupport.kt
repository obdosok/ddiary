package com.ddiary.ui.screen.composer

import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit

internal const val STORED_MEAL_ID = "meal-1"

/** A manual meal whose macros are not representable in the display text (1/3 g), so write-back drift shows. */
internal fun storedMeal(
    text: String = "Porridge",
    time: EventTime = EventTime(epochMs(2026, 12, 14, 11, 0), utcOffsetSeconds = 0),
    components: List<MealComponent> = listOf(thirdsComponent()),
    portionFactor: Double = 1.5,
    source: SourceId = SourceId.MANUAL,
): MealReading = MealReading(
    id = STORED_MEAL_ID,
    meal = MealRecord(
        text = text,
        components = components,
        source = source,
        portionFactor = portionFactor,
        duration = MealDuration.ABOUT_15,
    ),
    eventTime = time,
    externalId = null,
    updatedAtMs = 5L,
)

internal fun thirdsComponent(): MealComponent = MealComponent(
    name = "Oats",
    naturalUnit = NaturalUnit.SLICE,
    unitCount = 1.0 / 3.0,
    macrosPerUnit = Macronutrients(carbsGrams = 1.0 / 3.0, proteinGrams = 3.25, fatGrams = 1.5),
    gramsPerUnit = 35.0,
    texture = MealTexture.SOFT,
    isDish = true,
    macroSource = MacroSource.MANUAL,
)

internal fun ComposerViewModel.openMeal(meal: MealReading, repository: FakeMealRepository) {
    repository.seed(meal)
    onEditOpened(meal.id)
}
