package com.ddiary.model

/** Bolus insulin still to act (spec 0011 Behavior 6); basal insulin is never included. */
object InsulinOnBoard {
    private const val MS_PER_MINUTE = 60_000.0

    fun at(timeMs: Long, doses: List<BolusDose>, curveFor: (String) -> InsulinActionCurve): Double =
        doses.sumOf { dose ->
            dose.units * curveFor(dose.insulinId).remaining((timeMs - dose.timeMs) / MS_PER_MINUTE)
        }
}
