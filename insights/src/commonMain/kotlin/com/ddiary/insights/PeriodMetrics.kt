package com.ddiary.insights

/**
 * Period analytics over filled five-minute slots. Shares and [coverage] are unrounded fractions;
 * [meanMgDl], [cvPercent] are `null` only without data and the GMI values below 2880 filled slots
 * (docs/specs/0007-insights.md §5).
 */
data class PeriodMetrics(
    val period: AnalyticsPeriod,
    val targetRange: TargetRange,
    val windowStartUtcMs: Long,
    val windowEndUtcMs: Long,
    val sufficiency: Sufficiency,
    val coverage: Double,
    val daysWithData: Int,
    val filledSlots: Int,
    val inRange: Double,
    val below: Double,
    val veryLow: Double,
    val above: Double,
    val veryHigh: Double,
    val meanMgDl: Double?,
    val cvPercent: Double?,
    val gmiPercent: Double?,
    val gmiMmolPerMol: Double?,
    val agp: AmbulatoryGlucoseProfile,
)
