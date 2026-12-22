package com.ddiary.data

import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit

/** Shared column values of a stored meal or favourite component (docs/specs/0003-core-data.md). */
internal data class MealComponentColumns(
    val name: String,
    val unitCode: String,
    val quantity: Double,
    val gramsPerUnit: Double?,
    val texture: String?,
    val isDish: Boolean,
    val macroSource: String?,
    val carbsG: Double,
    val proteinG: Double,
    val fatG: Double,
    val sugarsShare: Double?,
) {
    val nameKey: String get() = componentNameKey(name)

    fun toComponent(): MealComponent = MealComponent(
        name = name,
        naturalUnit = NaturalUnit.fromCode(unitCode),
        unitCount = quantity,
        macrosPerUnit = Macronutrients(
            carbsGrams = carbsG,
            proteinGrams = proteinG,
            fatGrams = fatG,
        ),
        gramsPerUnit = gramsPerUnit,
        texture = texture?.let(MealTexture::fromCode),
        isDish = isDish,
        macroSource = macroSource?.let(MacroSource::fromCode),
        sugarsShare = sugarsShare,
    )
}

internal fun MealComponent.toColumns(): MealComponentColumns = MealComponentColumns(
    name = name,
    unitCode = naturalUnit.code,
    quantity = unitCount,
    gramsPerUnit = gramsPerUnit,
    texture = texture?.code,
    isDish = isDish,
    macroSource = macroSource?.code,
    carbsG = macrosPerUnit.carbsGrams,
    proteinG = macrosPerUnit.proteinGrams,
    fatG = macrosPerUnit.fatGrams,
    sugarsShare = sugarsShare,
)
