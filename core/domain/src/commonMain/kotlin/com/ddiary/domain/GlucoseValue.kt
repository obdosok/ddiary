package com.ddiary.domain

import kotlin.math.round

/**
 * Explicit domain value representing a blood glucose measurement.
 * Stores canonical mg/dL internally and converts deterministically to/from mmol/L.
 */
@ConsistentCopyVisibility
data class GlucoseValue private constructor(val mgDl: Double) {
    init {
        require(mgDl.isFinite() && mgDl > 0.0) { "Glucose value must be positive and finite, got $mgDl" }
    }

    val mmolL: Double
        get() = round((mgDl / MG_DL_PER_MMOL_L) * MMOL_L_ROUNDING_FACTOR) / MMOL_L_ROUNDING_FACTOR

    companion object {
        const val MG_DL_PER_MMOL_L: Double = 18.0182
        private const val MMOL_L_ROUNDING_FACTOR: Double = 10.0

        fun fromMgDl(value: Double): GlucoseValue = GlucoseValue(value)

        fun fromMmolL(value: Double): GlucoseValue {
            require(value.isFinite() && value > 0.0) { "Glucose value must be positive and finite, got $value" }
            return GlucoseValue(value * MG_DL_PER_MMOL_L)
        }
    }
}
