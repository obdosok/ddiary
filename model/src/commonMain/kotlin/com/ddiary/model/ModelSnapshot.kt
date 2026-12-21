package com.ddiary.model

/**
 * The model inputs at one evaluation time (spec 0011 Behavior 11). [curveFor] maps an insulin id to its curve;
 * [bolusDoses] never contain air shots or basal insulin; [meals] are the inputs of [cobGrams];
 * [defaults] are the default ISF and K_carb before manual priority.
 */
data class ModelSnapshot(
    val timeMs: Long,
    val parameters: ModelParameterSet,
    val curveFor: (String) -> InsulinActionCurve,
    val bolusDoses: List<BolusDose>,
    val iobUnits: Double,
    val cobGrams: Double,
    val meals: List<MealCarbs> = emptyList(),
    val defaults: ModelParameterSet = ModelParameterSet(null, null),
)
