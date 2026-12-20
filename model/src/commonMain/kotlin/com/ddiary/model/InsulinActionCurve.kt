package com.ddiary.model

/** Action of one bolus over time; minutes are since the dose (spec 0011 Public Types). */
interface InsulinActionCurve {
    val version: ModelVersion

    /** Fraction of the total effect per minute; the integral over the curve is 1. */
    fun activity(minutesSinceDose: Double): Double

    /** Fraction of the effect still to come: 1 at or before the dose, 0 at and after the end. */
    fun remaining(minutesSinceDose: Double): Double
}
