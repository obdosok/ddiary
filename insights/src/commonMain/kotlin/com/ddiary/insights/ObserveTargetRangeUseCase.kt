package com.ddiary.insights

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Observes the user's target range, falling back to [TargetRange.DEFAULT] when unset
 * (docs/specs/0007-insights.md §1).
 */
class ObserveTargetRangeUseCase(private val store: LevelBSettingsStore) {
    operator fun invoke(): Flow<TargetRange> = store.observeTargetRange()
        .map { it ?: TargetRange.DEFAULT }
        .distinctUntilChanged()
}
