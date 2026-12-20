package com.ddiary.insights

import com.ddiary.common.Clock
import kotlinx.coroutines.flow.first

internal const val MAX_SILENCE_MINUTES = 360

/**
 * Silences all glucose alerts for 1..360 minutes from now, or ends a silence early (D328,
 * docs/specs/0007-insights.md §5). Store failures and cancellation propagate to the caller.
 */
class SilenceAlertsUseCase(
    private val store: LevelBSettingsStore,
    private val clock: Clock,
) {
    /** Returns `false` and saves nothing when [minutes] is outside 1..360. */
    suspend fun silenceFor(minutes: Int): Boolean {
        if (minutes !in 1..MAX_SILENCE_MINUTES) return false
        val until = clock.nowUtcEpochMs() + minutes * MINUTE_MS
        save { it.copy(silencedUntilUtcMs = until) }
        return true
    }

    suspend fun endSilence() {
        save { it.copy(silencedUntilUtcMs = null) }
    }

    private suspend fun save(change: (AlertSettings) -> AlertSettings) {
        store.saveAlertSettings(change(store.observeAlertSettings().first()))
    }
}
