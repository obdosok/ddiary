package com.ddiary.model

/** A bolus dose as the model sees it; air shots are excluded by the caller (spec 0011). */
data class BolusDose(val timeMs: Long, val units: Double, val insulinId: String) {
    init {
        require(units.isFinite() && units >= 0.0) { "units must be non-negative and finite" }
        require(insulinId.isNotBlank()) { "insulinId must not be blank" }
    }
}
