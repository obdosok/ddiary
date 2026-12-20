package com.ddiary.insights

/**
 * 24-hour time in range: [Measured.percent] is the rounded share of filled slots that are in
 * range, and [Measured.coverage] is the unrounded fraction of the 288 five-minute slots that are
 * filled (an own reading or the 10-minute carry-forward). [NoData] means no slot was filled
 * (docs/specs/0007-insights.md §2).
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
