package com.ddiary.model

/**
 * The resolved ISF and K_carb, null when neither a manual value nor a default exists, and the gastric emptying
 * coefficients, which always have a value (spec 0011, Behavior 9 and 14).
 */
data class ModelParameterSet(
    val isf: ParameterValue<Double>?,
    val carbFactor: ParameterValue<Double>?,
    val gastricEmptying: GastricEmptyingParameters = GastricEmptyingParameters.DEFAULTS,
)
