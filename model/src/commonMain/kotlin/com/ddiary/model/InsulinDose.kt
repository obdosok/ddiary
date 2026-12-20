package com.ddiary.model

/** One logged insulin dose, bolus or basal, as input to [IsfDefaults] (spec 0011, Behavior 7). */
data class InsulinDose(val timeMs: Long, val units: Double, val isAirShot: Boolean) {
    init {
        require(units.isFinite() && units >= 0.0) { "units must be finite and not negative" }
    }
}
