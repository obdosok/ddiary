package com.ddiary.app.full

import com.ddiary.diary.MealEntryInput
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit

private val TABLET: NaturalUnit = NaturalUnit.fromCode("tablet")

/** The meal of [count] tablets of [gramsPerTablet] g: all carbohydrate, all sugars; kcal come from the domain type. */
internal fun dextroseMealInput(name: String, count: Int, gramsPerTablet: Double, time: EventTime) = MealEntryInput(
    text = name,
    eventTime = time,
    components = listOf(
        MealComponent(
            name = name,
            naturalUnit = TABLET,
            unitCount = count.toDouble(),
            macrosPerUnit = Macronutrients(carbsGrams = gramsPerTablet, proteinGrams = 0.0, fatGrams = 0.0),
            gramsPerUnit = gramsPerTablet,
            macroSource = MacroSource.MANUAL,
            sugarsShare = 1.0,
        ),
    ),
)
