package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.DataChange
import com.ddiary.insights.AlertCommand
import com.ddiary.platform.background.BackgroundJob
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Codes and a redacted error only: an alert's values never reach a log line (ADR 0008). */
internal class AlertFailureLog(
    private val logger: Logger,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    fun error(code: LogEventCode, throwable: Throwable) =
        log(Severity.ERROR, code, RedactedError.from(throwable))

    fun warn(code: LogEventCode) = log(Severity.WARN, code, error = null)

    private fun log(severity: Severity, code: LogEventCode, error: RedactedError?) {
        logger.log(
            LogRecord(
                traceId = TraceId(ids.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = severity,
                eventCode = code,
                error = error,
            ),
        )
    }

    companion object {
        val POST_FAILED = LogEventCode("alerts.post_failed")
        val RUN_FAILED = LogEventCode("alerts.run_failed")
        val POST_SKIPPED_NO_PERMISSION = LogEventCode("alerts.post_skipped_no_permission")
        val SETTINGS_INVALID_FALLBACK = LogEventCode("alerts.settings_invalid_fallback")
    }
}

/**
 * Runs the glucose alert use case on glucose and meal data changes and on every background tick, and hands its
 * commands to the [notifier] (T11.50). The use case is collected once, so two triggers at the same time
 * never post twice.
 */
internal class GlucoseAlertJob(
    private val changes: Flow<DataChange>,
    private val alerts: (Flow<Unit>) -> Flow<AlertCommand>,
    private val notifier: AlertNotifier,
    private val failures: AlertFailureLog,
    private val restartDelayMs: Long = RESTART_DELAY_MS,
    private val hypoAlert: HypoAlertState = HypoAlertState(),
) : BackgroundJob {
    private val ticks = Channel<Unit>(Channel.CONFLATED)
    private var collector: Job? = null

    // Longer than the cadence job's slowest tick, so this job never shortens the cadence.
    override val maxTickIntervalMs: Long = MAX_TICK_INTERVAL_MS

    override suspend fun onTick() {
        ticks.trySend(Unit)
    }

    override fun onStart(scope: CoroutineScope) {
        if (collector?.isActive == true) return
        collector = scope.launch { collectCommands() }
    }

    private suspend fun collectCommands() {
        val glucoseOrMeal = changes.filter { it == DataChange.GLUCOSE || it == DataChange.MEAL }.map { }
        val triggers = merge(glucoseOrMeal, ticks.receiveAsFlow())
        while (true) {
            // The evaluator's posting state lives in the use case, so a restart of the collection loses none.
            val failure = runCatching { alerts(triggers).collect(::deliver) }.exceptionOrNull() ?: return
            rethrowFatal(failure)
            failures.error(AlertFailureLog.RUN_FAILED, failure)
            delay(restartDelayMs)
            // The failed run may have used the trigger that starts the next one: evaluate after the restart.
            ticks.trySend(Unit)
        }
    }

    private suspend fun deliver(command: AlertCommand) {
        // Before the notification exists, so its acknowledgement always finds the post; the watch shows the
        // alert even when the phone could not.
        hypoAlert.onCommand(command)
        val failure = runCatching { notifier.apply(command) }.exceptionOrNull() ?: return
        rethrowFatal(failure)
        failures.error(AlertFailureLog.POST_FAILED, failure)
    }

    private fun rethrowFatal(failure: Throwable) {
        if (failure is CancellationException || failure is Error) throw failure
    }

    private companion object {
        const val MAX_TICK_INTERVAL_MS = 6 * 60_000L
        const val RESTART_DELAY_MS = 30_000L
    }
}
