package com.ddiary.insights

/**
 * 24-hour time in range: [Measured.percent] is the rounded share of slots with a reading that are
 * in range, and [Measured.coverage] is the unrounded fraction of the 288 five-minute slots with a
 * reading. [NoData] means no slot had a reading (docs/specs/0007-insights.md §2).
 */
sealed interface TimeInRange {
    data class Measured(
        val percent: Int,
        val coverage: Double,
        val belowShare: Double = 0.0,
        val aboveShare: Double = 0.0,
    ) : TimeInRange

    data object NoData : TimeInRange
}
