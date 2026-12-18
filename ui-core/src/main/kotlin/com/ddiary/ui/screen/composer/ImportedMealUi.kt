package com.ddiary.ui.screen.composer

import com.ddiary.diary.MealReading
import com.ddiary.domain.SourceId

/** Read-only imported meal: grams are only what the source reported (UI spec 0003 section 3). */
data class ImportedMealUi(
    val text: String,
    val carbsGrams: Double?,
    val proteinGrams: Double?,
    val fatGrams: Double?,
    val source: SourceId,
)

internal fun MealReading.toImportedMealUi(): ImportedMealUi = ImportedMealUi(
    text = meal.text,
    carbsGrams = meal.reportedCarbsGrams,
    proteinGrams = meal.reportedProteinGrams,
    fatGrams = meal.reportedFatGrams,
    source = meal.source,
)
