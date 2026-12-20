package com.ddiary.model

/** The user's manual ISF and K_carb; null means not set (spec 0011, Behavior 9). */
data class ManualParameters(val isf: Double?, val carbFactor: Double?) {
    init {
        require(isf == null || (isf.isFinite() && isf > 0.0)) { "manual isf must be positive" }
        require(carbFactor == null || (carbFactor.isFinite() && carbFactor > 0.0)) {
            "manual carbFactor must be positive"
        }
    }
}
