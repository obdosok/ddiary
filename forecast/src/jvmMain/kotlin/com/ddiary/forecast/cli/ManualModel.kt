package com.ddiary.forecast.cli

import com.ddiary.model.ExponentialInsulinCurve

/**
 * The manual parameters of a run, mg/dL per unit and mg/dL per gram. With [peakMinutes] and [durationMinutes]
 * (given together, whole minutes) every bolus insulin of the run uses that curve, the meaning of a manual timing
 * (spec 0011 Behavior 11); without them each insulin keeps its default curve.
 */
data class ManualModel(
    val isf: Double,
    val carbFactor: Double,
    val peakMinutes: Int? = null,
    val durationMinutes: Int? = null,
) {
    val curve: ExponentialInsulinCurve? =
        if (peakMinutes != null && durationMinutes != null) {
            ExponentialInsulinCurve(peakMinutes.toDouble(), durationMinutes.toDouble(), 0.0)
        } else {
            null
        }

    val curveText: String
        get() = if (peakMinutes != null && durationMinutes != null) {
            "peak $peakMinutes min, duration $durationMinutes min"
        } else {
            "default"
        }
}
