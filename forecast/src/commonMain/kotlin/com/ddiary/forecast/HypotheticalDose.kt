package com.ddiary.forecast

private const val MAX_HYPOTHETICAL_UNITS = 10.0

/** A What-if input only; it never appears in a result (module spec 0012 rule 2). */
data class HypotheticalDose(val timeMs: Long, val units: Double, val insulinId: String) {
    init {
        require(units.isFinite() && units in 0.0..MAX_HYPOTHETICAL_UNITS) { "units must be within 0.0..10.0" }
    }
}
