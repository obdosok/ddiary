package com.ddiary.forecast

/**
 * Simulates one hypothetical bolus at the context's `nowMs` through the same engine as the live forecast (module spec
 * 0012 rule 2). It starts from [INITIAL_UNITS], never searches over doses and returns the live result type.
 */
class WhatIfSimulation(private val engine: GlucoseForecastEngine) {
    fun simulate(context: ForecastContext, units: Double, insulinId: String): ForecastResult {
        require(units.isFinite() && units in INITIAL_UNITS..MAX_UNITS) { "units must be within 0.0..10.0" }
        require(insulinId.isNotBlank()) { "insulinId must not be blank" }
        require(context.hypotheticalDoses.isEmpty()) { "context must not carry hypothetical doses" }
        if (units == INITIAL_UNITS) return engine.forecast(context)
        val dose = HypotheticalDose(context.nowMs, units, insulinId)
        return engine.forecast(context.copy(hypotheticalDoses = listOf(dose)))
    }

    companion object {
        const val INITIAL_UNITS = 0.0
        const val MAX_UNITS = 10.0
    }
}
