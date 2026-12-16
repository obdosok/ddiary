package com.ddiary.insights

/** Position of a reading against the current [TargetRange] (docs/specs/0007-insights.md §4). */
enum class RangeStatus {
    BELOW,
    IN_RANGE,
    ABOVE,
}
