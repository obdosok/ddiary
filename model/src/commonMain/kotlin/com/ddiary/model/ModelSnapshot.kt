package com.ddiary.model

/**
 * The model inputs at one evaluation time (spec 0011 Behavior 11). [curveFor] maps an insulin id to its curve;
 * [bolusDoses] never contain air shots or basal insulin; [carbAppearance] is the one carb appearance of the
 * meals of the last 8 h, simulated to 240 min after [timeMs], [cobGrams] its carbs on board at [timeMs] and
 * [mealTimings] its per-meal inputs of the slow-meal rule; [defaults] are the default ISF and K_carb before
 * manual priority.
 */
data class ModelSnapshot(
    val timeMs: Long,
    val parameters: ModelParameterSet,
    val curveFor: (String) -> InsulinActionCurve,
    val bolusDoses: List<BolusDose>,
    val iobUnits: Double,
    val cobGrams: Double,
    val carbAppearance: CarbAppearance = CarbAppearance.NONE,
    val mealTimings: List<MealTiming> = emptyList(),
    val defaults: ModelParameterSet = ModelParameterSet(null, null),
)
