package com.ddiary.model

/**
 * The resolved gastric emptying coefficients R, R_L and L, each with its origin (spec 0011 Behavior 9 and 14).
 * [DEFAULTS] are the [GastricEmptyingCoefficients.PRIORS] of `meal-absorption` version 3.
 */
data class GastricEmptyingParameters(
    val poolKcalPerHour: ParameterValue<Double>,
    val liquidKcalPerHour: ParameterValue<Double>,
    val lagMinutes: ParameterValue<Double>,
) {
    fun coefficients(): GastricEmptyingCoefficients =
        GastricEmptyingCoefficients(poolKcalPerHour.value, liquidKcalPerHour.value, lagMinutes.value)

    companion object {
        val DEFAULTS: GastricEmptyingParameters = GastricEmptyingCoefficients.PRIORS.let { priors ->
            fun prior(value: Double) = ParameterValue(value, ParameterOrigin.DEFAULT, GastricEmptying.version)
            GastricEmptyingParameters(
                prior(priors.poolKcalPerHour),
                prior(priors.liquidKcalPerHour),
                prior(priors.lagMinutes),
            )
        }
    }
}
