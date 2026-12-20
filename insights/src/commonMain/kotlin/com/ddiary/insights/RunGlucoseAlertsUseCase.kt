package com.ddiary.insights

import com.ddiary.common.Clock
import com.ddiary.diary.GlucoseRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transform

private const val ALERT_WINDOW_MS = 3L * 60L * MINUTE_MS

/**
 * Turns triggers (glucose data changes and background ticks, mapped by the app) into alert
 * commands (docs/specs/0007-insights.md §5). Collect one flow at a time; acknowledgements are
 * applied at the next trigger. Failures propagate; cancellation is never swallowed.
 */
class RunGlucoseAlertsUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val settingsStore: LevelBSettingsStore,
    private val clock: Clock,
    private val evaluator: GlucoseAlertEvaluator = GlucoseAlertEvaluator(),
) {
    private val acknowledgements = Channel<Pair<AlertKind, Long>>(Channel.UNLIMITED)

    operator fun invoke(triggers: Flow<Unit>): Flow<AlertCommand> = triggers.transform {
        val nowMs = clock.nowUtcEpochMs()
        val window = glucoseRepository.observeReadingsBetween(nowMs - ALERT_WINDOW_MS, nowMs + 1L).first()
        val latest = glucoseRepository.observeLatestReading().first()
        val range = settingsStore.observeTargetRange().first()
        applyAcknowledgements()
        evaluator.evaluate(window, latest, range, nowMs).forEach { emit(it) }
    }

    /** Records the user's acknowledgement of the [kind] alert; safe to call from any thread. */
    fun acknowledge(kind: AlertKind) {
        acknowledgements.trySend(kind to clock.nowUtcEpochMs())
    }

    private fun applyAcknowledgements() {
        var next = acknowledgements.tryReceive().getOrNull()
        while (next != null) {
            evaluator.acknowledge(next.first, next.second)
            next = acknowledgements.tryReceive().getOrNull()
        }
    }
}
