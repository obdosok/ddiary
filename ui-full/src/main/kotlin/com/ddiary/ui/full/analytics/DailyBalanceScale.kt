package com.ddiary.ui.full.analytics

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

private const val DECADE = 10.0
private const val ISF_INTERVALS = 4
private const val BAR_INTERVALS = 3
private const val HALF_DECADE = 5.0
private const val THREE = 3.0
private val ISF_STEPS = listOf(1.0, 2.0, HALF_DECADE)
private val BAR_STEPS = listOf(1.0, 2.0, THREE, HALF_DECADE)

/** An ISF in mg/dL per unit as the number shown in [unit]. */
internal fun isfInUnit(mgDlPerU: Double, unit: DisplayUnit): Double = when (unit) {
    DisplayUnit.MG_DL -> mgDlPerU
    DisplayUnit.MMOL_L -> mgDlPerU / GlucoseValue.MG_DL_PER_MMOL_L
}

/** A y axis from 0 to [top] with gridlines every [step] and [decimals] in its labels. */
internal data class BalanceAxis(val top: Double, val step: Double) {
    val ticks: List<Double> get() = (0..floor(top / step + TOLERANCE).toInt()).map { it * step }
    val decimals: Int get() = if (step < 1) ceil(-log10(step) - TOLERANCE).toInt() else 0

    private companion object {
        const val TOLERANCE = 1e-9
    }
}

/** Twice the highest median or the highest day, whichever is lower, in the display unit (UI spec 0008). */
internal fun isfAxis(days: List<DailyBalancePoint>, unit: DisplayUnit): BalanceAxis {
    val highestDay = days.mapNotNull { it.isfMgDlPerU }.maxOrNull() ?: 1.0
    val highestMedian = days.mapNotNull { it.medianMgDlPerU }.maxOrNull()
    val top = isfInUnit(minOf(highestDay, highestMedian?.let { it * 2 } ?: highestDay), unit)
    return BalanceAxis(top, niceStep(top / ISF_INTERVALS, ISF_STEPS))
}

/** Whole steps up to the highest day of insulin. */
internal fun insulinAxis(days: List<DailyBalancePoint>): BalanceAxis {
    val highest = days.maxOfOrNull { it.bolusUnits + it.basalUnits }?.takeIf { it > 0.0 } ?: 1.0
    val step = niceStep(highest / BAR_INTERVALS, BAR_STEPS).coerceAtLeast(1.0)
    return BalanceAxis(ceil(highest / step) * step, step)
}

/** The smallest of [steps] times a power of ten that is at least [minimum]. */
private fun niceStep(minimum: Double, steps: List<Double>): Double {
    val decade = DECADE.pow(floor(log10(minimum)))
    return steps.map { it * decade }.firstOrNull { it >= minimum } ?: (decade * DECADE)
}
