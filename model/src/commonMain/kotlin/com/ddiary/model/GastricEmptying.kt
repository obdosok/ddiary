package com.ddiary.model

import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture

/**
 * Meal absorption version 3, the gastric emptying queue of spec 0011 Behavior 14 (docs/specs/0011-model.md):
 * the adapter from stored meals and the one [CarbAppearance] over all meals. Pure, no clock or storage.
 */
object GastricEmptying {
    private const val VERSION = 3

    val version: ModelVersion = ModelVersion("meal-absorption", VERSION)

    /**
     * The queue input of [meal] eaten at [timeMs], with the rescue detector applied against [glucose]. The grams
     * follow version 2: the portion factor scales the components, and a meal with source-reported carbs or with
     * no components is one component of its totals, with texture and sugars unknown.
     */
    fun inputOf(timeMs: Long, meal: MealRecord, glucose: GlucoseAtMeal?): AbsorptionMeal {
        val components = if (meal.reportedCarbsGrams != null || meal.components.isEmpty()) {
            listOf(totalsComponent(meal, glucose))
        } else {
            meal.components.map { componentOf(it.scale(meal.portionFactor), glucose) }
        }
        return AbsorptionMeal(timeMs, meal.duration?.minutes?.toDouble(), components)
    }

    /** The carb appearance of [meals] simulated from the first meal's time to [endMs]. */
    fun appearanceOf(
        meals: List<AbsorptionMeal>,
        endMs: Long,
        coefficients: GastricEmptyingCoefficients = GastricEmptyingCoefficients.PRIORS,
    ): CarbAppearance {
        if (meals.isEmpty()) return CarbAppearance.NONE
        require(endMs >= meals.minOf { it.timeMs }) { "The end must not be before the first meal" }
        return GastricEmptyingSimulation(meals, endMs, coefficients).run()
    }

    private fun componentOf(component: MealComponent, glucose: GlucoseAtMeal?): AbsorptionComponent {
        val macros = component.totalMacros
        return AbsorptionComponent(
            carbsGrams = macros.carbsGrams,
            fatGrams = macros.fatGrams,
            proteinGrams = macros.proteinGrams,
            liquid = component.texture == MealTexture.LIQUID,
            sugarsShare = component.sugarsShare,
            rescue = RescueDetector.marks(macros.carbsGrams, component.texture, component.sugarsShare, glucose),
        )
    }

    private fun totalsComponent(meal: MealRecord, glucose: GlucoseAtMeal?): AbsorptionComponent {
        val components = meal.totalMacros
        val carbs = meal.carbsGrams ?: 0.0
        return AbsorptionComponent(
            carbsGrams = carbs,
            fatGrams = meal.reportedFatGrams ?: components.fatGrams,
            proteinGrams = meal.reportedProteinGrams ?: components.proteinGrams,
            liquid = false,
            sugarsShare = null,
            rescue = RescueDetector.marks(carbs, texture = null, sugarsShare = null, glucose = glucose),
        )
    }
}
