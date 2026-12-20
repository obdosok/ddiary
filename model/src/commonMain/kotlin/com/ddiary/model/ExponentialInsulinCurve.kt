package com.ddiary.model

import kotlin.math.exp

/** Exponential action curve, `insulin-action-exponential` version 1 (spec 0011 Behavior 4). */
class ExponentialInsulinCurve(
    val peakMinutes: Double,
    val durationMinutes: Double,
    val delayMinutes: Double,
) : InsulinActionCurve {
    init {
        require(peakMinutes.isFinite() && peakMinutes > 0.0) { "peak must be positive and finite" }
        require(durationMinutes.isFinite()) { "duration must be finite" }
        require(peakMinutes < durationMinutes / 2) { "peak must be below half of the duration" }
        require(delayMinutes.isFinite() && delayMinutes >= 0.0) { "delay must be non-negative and finite" }
    }

    override val version = ModelVersion(MODEL_ID, 1)

    private val peakRatio = peakMinutes / durationMinutes
    private val tau = peakMinutes * (1 - peakRatio) / (1 - 2 * peakRatio)
    private val a = 2 * tau / durationMinutes
    private val s = 1 / (1 - a + (1 + a) * exp(-durationMinutes / tau))

    override fun activity(minutesSinceDose: Double): Double {
        val t = minutesSinceDose - delayMinutes
        if (t <= 0.0 || t >= durationMinutes) return 0.0
        return s / (tau * tau) * t * (1 - t / durationMinutes) * exp(-t / tau)
    }

    override fun remaining(minutesSinceDose: Double): Double {
        val t = minutesSinceDose - delayMinutes
        return when {
            t <= 0.0 -> 1.0
            t >= durationMinutes -> 0.0
            else -> 1 - s * (1 - a) * ((t * t / (tau * durationMinutes * (1 - a)) - t / tau - 1) * exp(-t / tau) + 1)
        }
    }

    private companion object {
        const val MODEL_ID = "insulin-action-exponential"
    }
}
