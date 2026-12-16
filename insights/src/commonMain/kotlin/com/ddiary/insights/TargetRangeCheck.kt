package com.ddiary.insights

/**
 * Outcome of target-range dialog validation; `:ui-full` renders the field errors and the order
 * error inline (docs/specs/ui/0014-level-b-basics.md §2).
 */
sealed interface TargetRangeCheck {
    data class Valid(val range: TargetRange) : TargetRangeCheck

    data class Invalid(
        val low: BoundError?,
        val high: BoundError?,
        val orderError: Boolean,
    ) : TargetRangeCheck
}
