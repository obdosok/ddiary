package com.ddiary.model

import kotlin.math.floor

/** Default ISF in mg/dL per U from the total daily dose (spec 0011, Behavior 7). */
object IsfDefaults {
    val VERSION = ModelVersion("isf-default-tdd", 1)
    const val WINDOW_DAYS = 7
    const val MIN_DAYS_WITH_INSULIN = 3
    private const val NUMERATOR = 1960.0
    private const val SECONDS_PER_DAY = 86_400L
    private const val MS_PER_SECOND = 1_000L

    /**
     * `1960 / TDD` with TDD the mean daily total of non-air-shot units over the complete local days of the
     * 7 before the evaluation day that have logged insulin; null below 3 such days or when TDD is 0.
     */
    fun fromTotalDailyDose(
        doses: List<InsulinDose>,
        evaluationTimeMs: Long,
        utcOffsetSeconds: Int,
    ): ParameterValue<Double>? {
        val evaluationDay = localDay(evaluationTimeMs, utcOffsetSeconds)
        val window = (evaluationDay - WINDOW_DAYS)..(evaluationDay - 1)
        val windowDoses = doses.filter { !it.isAirShot && localDay(it.timeMs, utcOffsetSeconds) in window }
        val daysWithInsulin = windowDoses.map { localDay(it.timeMs, utcOffsetSeconds) }.distinct().size
        if (daysWithInsulin < MIN_DAYS_WITH_INSULIN) return null
        val tdd = windowDoses.sumOf { it.units } / daysWithInsulin
        return if (tdd <= 0.0) {
            null
        } else {
            ParameterValue(NUMERATOR / tdd, ParameterOrigin.DEFAULT, VERSION)
        }
    }

    private fun localDay(timeMs: Long, utcOffsetSeconds: Int): Long =
        floor((timeMs / MS_PER_SECOND + utcOffsetSeconds).toDouble() / SECONDS_PER_DAY).toLong()
}
