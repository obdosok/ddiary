package com.ddiary.insights

import com.ddiary.common.Clock
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.MealRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transform

internal const val ALERT_WINDOW_MS = 3L * 60L * MINUTE_MS

// The write path accepts readings up to 60 s ahead of the clock (spec 0003).
internal const val FUTURE_READING_TOLERANCE_MS = MINUTE_MS

private data class Acknowledgement(val kind: AlertKind, val postId: Long, val atMs: Long)

/**
 * Turns triggers (glucose data changes and background ticks, mapped by the app) into alert
 * commands (docs/specs/0007-insights.md §5). Collect one flow at a time; acknowledgements are
 * applied at the next trigger. Failures propagate; cancellation is never swallowed.
 */
class RunGlucoseAlertsUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val mealRepository: MealRepository,
    private val observeTargetRange: ObserveTargetRangeUseCase,
    private val observeAlertSettings: () -> Flow<AlertSettings>,
    private val clock: Clock,
    private val evaluator: GlucoseAlertEvaluator = GlucoseAlertEvaluator(),
) {
    private val acknowledgements = Channel<Acknowledgement>(Channel.UNLIMITED)

    operator fun invoke(triggers: Flow<Unit>): Flow<AlertCommand> = triggers.transform {
        val nowMs = clock.nowUtcEpochMs()
        val to = nowMs + FUTURE_READING_TOLERANCE_MS + 1L
        val window = glucoseRepository.observeReadingsBetween(nowMs - ALERT_WINDOW_MS, to).first()
        val rescueMeals = mealRepository.observeMealsBetween(nowMs - ALERT_WINDOW_MS, to).first()
            .filter { (it.meal.carbsGrams ?: 0.0) > 0.0 }
            .map { it.eventTime.utcEpochMs }
        val latest = glucoseRepository.observeLatestReading().first()
        val range = observeTargetRange().first()
        val settings = observeAlertSettings().first()
        applyAcknowledgements()
        evaluator.evaluate(AlertReadings(window, latest), range, settings, nowMs, rescueMeals).forEach { emit(it) }
    }

    /** Records the user's acknowledgement of post [postId] of [kind]; safe to call from any thread. */
    fun acknowledge(kind: AlertKind, postId: Long) {
        acknowledgements.trySend(Acknowledgement(kind, postId, clock.nowUtcEpochMs()))
    }

    private fun applyAcknowledgements() {
        var next = acknowledgements.tryReceive().getOrNull()
        while (next != null) {
            evaluator.acknowledge(next.kind, next.postId, next.atMs)
            next = acknowledgements.tryReceive().getOrNull()
        }
    }
}
