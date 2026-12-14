package com.ddiary.domain.insulin

/** Insulin dose in units (U), non-negative and finite (see docs/specs/0001-core-domain.md). */
data class InsulinUnits(val units: Double) {
    init {
        // The message is static so a rejected dose never travels with the error (docs/specs/0001-core-domain.md).
        require(units.isFinite() && units >= 0.0) {
            "Insulin units must be non-negative and finite"
        }
    }
}
