package com.ddiary.diary

import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit

/** One component of a [RepeatMealDraft]; a `null` macro is not reported and stays empty in the form. */
data class RepeatComponent(
    val name: String,
    val naturalUnit: NaturalUnit,
    val unitCount: Double,
    val carbsGramsPerUnit: Double?,
    val proteinGramsPerUnit: Double?,
    val fatGramsPerUnit: Double?,
    val gramsPerUnit: Double?,
    val texture: MealTexture?,
    val isDish: Boolean,
    val macroSource: MacroSource?,
    val sugarsShare: Double? = null,
)

internal fun MealComponent.toRepeatComponent(): RepeatComponent = RepeatComponent(
    name = name,
    naturalUnit = naturalUnit,
    unitCount = unitCount,
    carbsGramsPerUnit = macrosPerUnit.carbsGrams,
    proteinGramsPerUnit = macrosPerUnit.proteinGrams,
    fatGramsPerUnit = macrosPerUnit.fatGrams,
    gramsPerUnit = gramsPerUnit,
    texture = texture,
    isDish = isDish,
    macroSource = macroSource,
    sugarsShare = sugarsShare,
)
