package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MacroSource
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
                components = listOfNotNull(importedPortion(source)),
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

    // Reported grams are whole-meal values, so they become the per-unit macros of one portion.
    private fun importedPortion(source: MealReading): RepeatComponent? {
        val meal = source.meal
        val carbs = meal.reportedCarbsGrams ?: return null
        return RepeatComponent(
            name = meal.text.trim().ifBlank { PORTION_NAME },
            naturalUnit = NaturalUnit.PORTION,
            unitCount = 1.0,
            carbsGramsPerUnit = carbs,
            proteinGramsPerUnit = meal.reportedProteinGrams,
            fatGramsPerUnit = meal.reportedFatGrams,
            gramsPerUnit = null,
            texture = null,
            isDish = false,
            macroSource = MacroSource.HISTORY,
        )
    }

    private companion object {
        // The fallback name of an imported meal without text; a text names the component after it (T04.35).
        const val PORTION_NAME = "portion"
    }
}
