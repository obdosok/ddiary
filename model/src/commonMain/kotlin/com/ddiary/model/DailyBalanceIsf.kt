package com.ddiary.model

import com.ddiary.common.LocalOffsetResolver
import com.ddiary.diary.InsulinRecord
import com.ddiary.domain.insulin.InsulinCategory
import kotlin.math.abs

/** The pure computation of the daily-balance ISF series (spec 0011 Behavior 15, docs/specs/0011-model.md). */
object DailyBalanceIsf {
    val version: ModelVersion = ModelVersion("daily-balance-isf", 1)
    const val SERIES_DAYS = 90
    const val MEDIAN_DAYS = 10
    private const val MEDIAN_MIN_DAYS = 5
    private const val MIN_CARBS_GRAMS = 40.0
    private const val MIN_BOLUS_UNITS = 4.0
    private const val SLOT_MS = 15 * 60_000L
    private const val MIN_COVERED_PERCENT = 70
    private const val PERCENT = 100
    private const val ANCHOR_MEDIAN_MS = 15 * 60_000L
    private const val DAY_START_MS = 4 * 3_600_000L
    private const val MS_PER_DAY = 86_400_000L
    private const val MS_PER_SECOND = 1_000L

    /** How far from an anchor a reading still counts, so how far around a window its glucose is read. */
    const val ANCHOR_REACH_MS = 120 * 60_000L

    /** The last [count] ended windows, oldest first. */
    fun windows(nowMs: Long, offsets: LocalOffsetResolver, count: Int): List<BalanceWindow> {
        val localNowMs = nowMs + offsets.offsetSecondsAt(nowMs) * MS_PER_SECOND
        val running = (localNowMs - DAY_START_MS).floorDiv(MS_PER_DAY)
        return (running - count until running).map {
            BalanceWindow(it, dayStartMs(it, offsets), dayStartMs(it + 1, offsets))
        }
    }

    /** The value of [window] from the records around it; the inputs may reach beyond the window. */
    fun day(
        window: BalanceWindow,
        meals: List<TimedMeal>,
        doses: List<InsulinRecord>,
        glucose: List<GlucosePoint>,
        carbFactorMgDlPerG: Double,
    ): BalanceDay {
        val span = window.startMs until window.endMs
        val injected = doses.filter { !it.isAirShot && it.eventTime.utcEpochMs in span }
        val bolus = injected.filter { it.category == InsulinCategory.BOLUS }.sumOf { it.dose.units }
        val basal = injected.filter { it.category == InsulinCategory.BASAL }.sumOf { it.dose.units }
        val start = anchor(window.startMs, glucose)
        val end = anchor(window.endMs, glucose)
        val carbs = meals.filter { it.timeMs in span }.map { it.meal.carbsGrams }
        val known = carbs.filterNotNull().sum()

        val drop = when {
            start == null || end == null -> BalanceDrop.NO_ANCHOR
            !covered(window, glucose) -> BalanceDrop.LOW_COVERAGE
            null in carbs -> BalanceDrop.UNKNOWN_CARBS
            known < MIN_CARBS_GRAMS -> BalanceDrop.FEW_CARBS
            bolus < MIN_BOLUS_UNITS -> BalanceDrop.FEW_BOLUS
            start + known * carbFactorMgDlPerG - end <= 0.0 -> BalanceDrop.NOT_POSITIVE
            else -> null
        }
        val value = if (drop == null && start != null && end != null) {
            (start + known * carbFactorMgDlPerG - end) / bolus
        } else {
            null
        }
        return BalanceDay(window.epochDay, value, drop, bolus, basal)
    }

    /** The last [SERIES_DAYS] of [days] (ordered by date) with their rolling medians. */
    fun series(days: List<BalanceDay>): List<BalanceDay> = days.takeLast(SERIES_DAYS).map { day ->
        val dates = day.epochDay - MEDIAN_DAYS + 1..day.epochDay
        val values = days.filter { it.epochDay in dates }.mapNotNull { it.isfMgDlPerU }
        day.copy(medianMgDlPerU = if (values.size >= MEDIAN_MIN_DAYS) median(values) else null)
    }

    /** Local 04:00 of [epochDay]; the second pass takes the offset in force there, not at the first guess. */
    private fun dayStartMs(epochDay: Long, offsets: LocalOffsetResolver): Long {
        val localMs = epochDay * MS_PER_DAY + DAY_START_MS
        val guess = localMs - offsets.offsetSecondsAt(localMs) * MS_PER_SECOND
        return localMs - offsets.offsetSecondsAt(guess) * MS_PER_SECOND
    }

    private fun anchor(timeMs: Long, glucose: List<GlucosePoint>): Double? {
        val near = glucose.filter { abs(it.timeMs - timeMs) <= ANCHOR_MEDIAN_MS }
        if (near.isNotEmpty()) return median(near.map { it.mgDl })
        return glucose.filter { abs(it.timeMs - timeMs) <= ANCHOR_REACH_MS }
            .minByOrNull { abs(it.timeMs - timeMs) }
            ?.mgDl
    }

    private fun covered(window: BalanceWindow, glucose: List<GlucosePoint>): Boolean {
        val slots = (window.endMs - window.startMs) / SLOT_MS
        val filled = glucose.filter { it.timeMs >= window.startMs && it.timeMs < window.endMs }
            .mapTo(HashSet()) { (it.timeMs - window.startMs) / SLOT_MS }
        return filled.size * PERCENT >= slots * MIN_COVERED_PERCENT
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
    }
}
