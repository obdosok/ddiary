package com.ddiary.insights

/** Outcome of saving the target range (docs/specs/ui/0014-level-b-basics.md §3). */
sealed interface UpdateTargetRangeResult {
    data object Saved : UpdateTargetRangeResult

    data object StorageFailed : UpdateTargetRangeResult
}
