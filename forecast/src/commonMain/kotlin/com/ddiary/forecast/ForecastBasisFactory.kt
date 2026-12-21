package com.ddiary.forecast

import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.model.DefaultInsulinCurves
import com.ddiary.model.ExponentialInsulinCurve
import com.ddiary.model.InsulinActionCurve

private const val MS_PER_MINUTE_BASIS = 60_000L

/** Builds the [ForecastBasis] of a context, so every health outcome carries the same facts (spec 0012 rule 8). */
internal fun forecastBasis(context: ForecastContext): ForecastBasis {
    val newest = context.readings.lastOrNull()
    val age = newest?.let { ((context.nowMs - it.timeMs) / MS_PER_MINUTE_BASIS).toInt().coerceAtLeast(0) }
    return ForecastBasis(curveOrigin(context), age)
}

/**
 * The curve of the newest bolus insulin: `MANUAL` when the snapshot resolves it to something other than the built-in
 * default for that id (spec 0011 Behavior 11), `DEFAULT` otherwise and with no bolus at all.
 */
private fun curveOrigin(context: ForecastContext): InsulinCurveOrigin {
    val newest = context.snapshot.bolusDoses.maxByOrNull { it.timeMs }
    if (newest == null) return InsulinCurveOrigin.DEFAULT
    val id = newest.insulinId
    val resolved = shape(context.snapshot.curveFor(id))
    val default = shape(DefaultInsulinCurves.forCatalogId(id, InsulinCategory.BOLUS))
    return if (resolved != null && resolved == default) InsulinCurveOrigin.DEFAULT else InsulinCurveOrigin.MANUAL
}

private fun shape(curve: InsulinActionCurve): List<Double>? =
    (curve as? ExponentialInsulinCurve)?.let { listOf(it.peakMinutes, it.durationMinutes, it.delayMinutes) }
