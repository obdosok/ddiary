package com.ddiary.model

import com.ddiary.diary.GlucoseSample
import kotlin.math.abs

/**
 * Glucose at a meal for the rescue detector (spec 0011 Behavior 14, docs/specs/0011-model.md): [mgDl] and the
 * fall over about 15 min in mg/dL per minute, positive while falling, null when no earlier reading fits.
 */
data class GlucoseAtMeal(val mgDl: Double, val fallMgDlPerMin: Double?) {
    init {
        require(mgDl.isFinite() && mgDl > 0.0) { "Glucose must be finite and positive, got $mgDl" }
        require(fallMgDlPerMin == null || fallMgDlPerMin.isFinite()) { "Fall rate must be null or finite" }
    }

    companion object {
        private const val MS_PER_MINUTE = 60_000.0

        // evidence `hypothesis` (lead decision, T08.32): the reading's window before the meal, spec 0011 Behavior 14.
        private const val READING_WINDOW_MINUTES = 10.0

        // evidence `hypothesis` (lead decision, T08.32): the fall is measured over about 15 min, spec 0011 Behavior 14.
        private const val FALL_SPAN_MINUTES = 15.0

        // evidence `hypothesis` (lead decision, T08.32): shortest accepted fall span, spec 0011 Behavior 14.
        private const val FALL_SPAN_MIN_MINUTES = 10.0

        // evidence `hypothesis` (lead decision, T08.32): longest accepted fall span, spec 0011 Behavior 14.
        private const val FALL_SPAN_MAX_MINUTES = 20.0

        /**
         * The newest of [samples] within 10 min before [mealTimeMs] (never a later one), with the fall to the
         * reading nearest 15 min before it when that one is 10–20 min earlier; null without such a reading.
         */
        fun of(mealTimeMs: Long, samples: List<GlucoseSample>): GlucoseAtMeal? {
            val sorted = samples.sortedBy { it.utcEpochMs }
            val newest = sorted.lastOrNull {
                val before = minutesBetween(it.utcEpochMs, mealTimeMs)
                before >= 0.0 && before <= READING_WINDOW_MINUTES
            }
            return newest?.let { GlucoseAtMeal(it.value.mgDl, fallTo(it, sorted)) }
        }

        private fun fallTo(newest: GlucoseSample, sorted: List<GlucoseSample>): Double? {
            val earlier = sorted
                .filter {
                    val before = minutesBetween(it.utcEpochMs, newest.utcEpochMs)
                    before >= FALL_SPAN_MIN_MINUTES && before <= FALL_SPAN_MAX_MINUTES
                }
                .minByOrNull { abs(minutesBetween(it.utcEpochMs, newest.utcEpochMs) - FALL_SPAN_MINUTES) }
            return earlier?.let {
                (it.value.mgDl - newest.value.mgDl) / minutesBetween(it.utcEpochMs, newest.utcEpochMs)
            }
        }

        private fun minutesBetween(earlierMs: Long, laterMs: Long): Double = (laterMs - earlierMs) / MS_PER_MINUTE
    }
}
