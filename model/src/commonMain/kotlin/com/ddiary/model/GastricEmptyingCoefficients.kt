package com.ddiary.model

/**
 * The personal coefficients of the queue: the solid pool rate R, the liquid phase rate R_L and the solid lag L
 * (spec 0011 Behavior 14). [PRIORS] are the Behavior 14 priors; the manual override resolves in
 * [GastricEmptyingParameters].
 */
data class GastricEmptyingCoefficients(
    val poolKcalPerHour: Double,
    val liquidKcalPerHour: Double,
    val lagMinutes: Double,
) {
    init {
        require(poolKcalPerHour.isFinite() && poolKcalPerHour > 0.0) { "R must be finite and positive" }
        require(liquidKcalPerHour.isFinite() && liquidKcalPerHour > 0.0) { "R_L must be finite and positive" }
        require(lagMinutes.isFinite() && lagMinutes >= 0.0) { "L must be finite and not negative" }
    }

    companion object {
        // evidence `hypothesis` (value for solid mixed meals): prior R, spec 0011 Behavior 14.
        private const val PRIOR_POOL_KCAL_PER_HOUR = 120.0

        // evidence `research` direction, `hypothesis` size: prior R_L, spec 0011 Behavior 14.
        private const val PRIOR_LIQUID_KCAL_PER_HOUR = 180.0

        // evidence `research`: prior L, lag phase of solid emptying, spec 0011 Behavior 14.
        private const val PRIOR_LAG_MINUTES = 30.0

        val PRIORS: GastricEmptyingCoefficients =
            GastricEmptyingCoefficients(PRIOR_POOL_KCAL_PER_HOUR, PRIOR_LIQUID_KCAL_PER_HOUR, PRIOR_LAG_MINUTES)
    }
}
