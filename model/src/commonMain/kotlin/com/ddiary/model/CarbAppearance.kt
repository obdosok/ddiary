package com.ddiary.model

import kotlin.math.roundToLong

/**
 * The carb appearance of all meals, simulated once by [GastricEmptying] (spec 0011 Behavior 14,
 * docs/specs/0011-model.md). Times are epoch milliseconds. Before the first meal and after the simulated end
 * the rate is 0, and the carbs on board keep their value at the nearer end.
 */
class CarbAppearance internal constructor(
    private val originMs: Long,
    private val minutes: DoubleArray,
    private val absorbed: DoubleArray,
    private val onBoard: DoubleArray,
    private val mealAbsorbed: List<DoubleArray>,
    private val mealCarbs: DoubleArray,
) {
    /** Per input meal, in input order: when half of its carbs have appeared; null without carbs or by the end. */
    val halfAbsorbedAtMs: List<Long?> = mealCarbs.indices.map { absorbedFractionReachedAtMs(it, HALF) }

    /** Grams per minute appearing from the gut at [timeMs]. */
    fun rateAt(timeMs: Long): Double {
        val step = stepAt(minutesOf(timeMs)) ?: return 0.0
        return (absorbed[step + 1] - absorbed[step]) / (minutes[step + 1] - minutes[step])
    }

    /** Grams not yet appeared at [timeMs]: in the stomach, in the gut, or not yet eaten. */
    fun onBoardAt(timeMs: Long): Double {
        val at = minutesOf(timeMs)
        val step = stepAt(at)
        return when {
            minutes.isEmpty() -> 0.0
            step != null -> {
                val share = (at - minutes[step]) / (minutes[step + 1] - minutes[step])
                onBoard[step] + share * (onBoard[step + 1] - onBoard[step])
            }
            at < minutes.first() -> onBoard.first()
            else -> onBoard.last()
        }
    }

    /** When meal [index] has [fraction] of its carbs appeared, linear within a step; null if never by the end. */
    internal fun absorbedFractionReachedAtMs(index: Int, fraction: Double): Long? {
        val target = fraction * mealCarbs[index]
        val curve = mealAbsorbed[index]
        // Nothing is absorbed at the first point, so a positive target is first reached at index 1 or later.
        val reached = if (target > 0.0) curve.indexOfFirst { it >= target } else -1
        if (reached < 1) return null
        val share = (target - curve[reached - 1]) / (curve[reached] - curve[reached - 1])
        return msOf(minutes[reached - 1] + share * (minutes[reached] - minutes[reached - 1]))
    }

    private fun minutesOf(timeMs: Long): Double = (timeMs - originMs) / MS_PER_MINUTE

    private fun msOf(minute: Double): Long = originMs + (minute * MS_PER_MINUTE).roundToLong()

    // The step [minutes[i], minutes[i + 1]) holding [at], or null outside the simulated span.
    private fun stepAt(at: Double): Int? {
        if (minutes.size < 2 || at < minutes.first() || at >= minutes.last()) return null
        var low = 0
        var high = minutes.size - 1
        while (high - low > 1) {
            val middle = (low + high) / 2
            if (minutes[middle] <= at) low = middle else high = middle
        }
        return low
    }

    internal companion object {
        private const val MS_PER_MINUTE = 60_000.0
        private const val HALF = 0.5

        val NONE = CarbAppearance(0L, DoubleArray(0), DoubleArray(0), DoubleArray(0), emptyList(), DoubleArray(0))
    }
}
