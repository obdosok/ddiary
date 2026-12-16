package com.ddiary.insights

/**
 * Unrounded five-minute difference of recorded readings in mg/dL and its descriptive [TrendArrow]
 * (docs/specs/0007-insights.md §3).
 */
data class GlucoseTrend(val delta5MgDl: Double, val arrow: TrendArrow)

/** Descriptive arrow for a [GlucoseTrend] (docs/specs/0007-insights.md §3). */
enum class TrendArrow {
    FALLING_VERY_FAST,
    FALLING_FAST,
    FALLING,
    FLAT,
    RISING,
    RISING_FAST,
    RISING_VERY_FAST,
}
