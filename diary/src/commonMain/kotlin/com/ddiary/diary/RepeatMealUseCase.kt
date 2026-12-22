package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit

/** Builds a new draft from a saved meal; a pure function of the reading and the clock, the source is never touched. */
class RepeatMealUseCase(private val clock: Clock) {
    fun repeat(source: MealReading): RepeatMealDraft {
        val now = EventTime(clock.nowUtcEpochMs(), clock.currentUtcOffsetSeconds())
        val meal = source.meal
        return if (meal.isImported) {
            RepeatMealDraft(
                text = meal.text,
                eventTime = now,
                components = listOfNotNull(meal.importedPortion()),
                portionFactor = 1.0,
                duration = null,
            )
        } else {
            RepeatMealDraft(
                text = meal.text,
                eventTime = now,
                components = meal.components.map { it.toRepeatComponent() },
                portionFactor = meal.portionFactor,
                duration = meal.duration,
            )
        }
    }
}

// Reported grams are whole-meal values, so they become the per-unit macros of one portion; the text names it (T04.35).
fun MealRecord.importedPortion(): RepeatComponent? {
    val carbs = reportedCarbsGrams ?: return null
    return RepeatComponent(
        name = text.trim().ifBlank { IMPORTED_PORTION_NAME },
        naturalUnit = NaturalUnit.PORTION,
        unitCount = 1.0,
        carbsGramsPerUnit = carbs,
        proteinGramsPerUnit = reportedProteinGrams,
        fatGramsPerUnit = reportedFatGrams,
        gramsPerUnit = null,
        texture = null,
        isDish = false,
        macroSource = MacroSource.HISTORY,
        sugarsShare = null,
    )
}

// The fallback name of an imported meal without text.
private const val IMPORTED_PORTION_NAME = "portion"
