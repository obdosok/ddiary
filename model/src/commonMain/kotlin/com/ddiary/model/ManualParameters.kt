package com.ddiary.model

/**
 * The user's manual ISF, K_carb and gastric emptying coefficients R, R_L and L; null means not set
 * (spec 0011, Behavior 9 and 14). L may be 0.
 */
data class ManualParameters(
    val isf: Double?,
    val carbFactor: Double?,
    val poolKcalPerHour: Double? = null,
    val liquidKcalPerHour: Double? = null,
    val lagMinutes: Double? = null,
) {
    init {
        require(isf == null || (isf.isFinite() && isf > 0.0)) { "manual isf must be positive" }
        require(carbFactor == null || (carbFactor.isFinite() && carbFactor > 0.0)) {
            "manual carbFactor must be positive"
        }
        require(poolKcalPerHour == null || (poolKcalPerHour.isFinite() && poolKcalPerHour > 0.0)) {
            "manual R must be positive"
        }
        require(liquidKcalPerHour == null || (liquidKcalPerHour.isFinite() && liquidKcalPerHour > 0.0)) {
            "manual R_L must be positive"
        }
        require(lagMinutes == null || (lagMinutes.isFinite() && lagMinutes >= 0.0)) {
            "manual L must not be negative"
        }
    }
}
