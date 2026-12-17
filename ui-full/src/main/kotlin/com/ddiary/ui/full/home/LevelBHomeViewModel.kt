package com.ddiary.ui.full.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.RangeStatus
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TimeInRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

private const val STATE_STOP_TIMEOUT_MS = 5_000L

/**
 * State holder of the Level B Home content: target range, range status, app-computed trend, and
 * 24-hour TIR, combined into one immutable state (UI spec 0014 sections 2 and 3).
 */
class LevelBHomeViewModel(
    observeTargetRange: () -> Flow<TargetRange>,
    observeLatestRangeStatus: () -> Flow<RangeStatus?>,
    observeGlucoseTrend: () -> Flow<GlucoseTrend?>,
    observeTimeInRange: () -> Flow<TimeInRange>,
) : ViewModel() {
    val state: StateFlow<LevelBHomeState?> = combine(
        observeTargetRange(),
        observeLatestRangeStatus(),
        observeGlucoseTrend(),
        observeTimeInRange(),
    ) { range, status, trend, timeInRange ->
        LevelBHomeState(range = range, status = status, trend = trend, timeInRange = timeInRange)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STATE_STOP_TIMEOUT_MS),
        initialValue = null,
    )
}
