package com.ddiary.ui.screen.chart

import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.sleep.SleepSession
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartSleepData
import com.ddiary.ui.chart.ChartSleepSession
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

internal val CHART_SLEEP_LOAD_FAILED = LogEventCode("ui.chart_sleep_load_failed")

private data class SleepRangeKey(val range: ChartLoadedRange, val following: Boolean)

/**
 * Observes the sleep of the chart's loaded range for the fullscreen strip (UI spec 0018), on the
 * same range rules as [ChartActivityObserver]. A read failure is logged without any value and leaves
 * the strip absent; it never touches the glucose state.
 */
internal class ChartSleepObserver(
    private val dependencies: ChartDependencies,
    private val state: MutableStateFlow<ChartUiState>,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        state
            .map { current ->
                val range = current.navigation.loadedRange
                    ?: chartDefaultLoadedRange(dependencies.clock.nowUtcEpochMs())
                SleepRangeKey(range, following = !current.navigation.customRange)
            }
            .distinctUntilChanged()
            .flatMapLatest { key -> observe(key) }
            .launchIn(scope)
    }

    private fun observe(key: SleepRangeKey) = flow {
        val upper = if (key.following) Long.MAX_VALUE else key.range.toUtcMs - 1
        val failure = runCatching {
            emitAll(
                dependencies.observeSleepWindow(key.range.fromUtcMs..upper).map { sessions ->
                    state.update { it.copy(sleep = sessions.toChartSleep(key.range)) }
                },
            )
        }.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        if (failure != null) {
            logFailure(failure)
            state.update { it.copy(sleep = ChartSleepData()) }
        }
    }

    private fun logFailure(failure: Throwable) {
        dependencies.logger.log(
            LogRecord(
                traceId = TraceId(dependencies.idGenerator.nextId()),
                utcEpochMs = dependencies.clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = CHART_SLEEP_LOAD_FAILED,
                error = RedactedError.from(failure),
            ),
        )
    }
}

/** Keeps the sessions overlapping [range]. */
internal fun List<SleepSession>.toChartSleep(range: ChartLoadedRange): ChartSleepData = ChartSleepData(
    sessions = filter { it.start.utcEpochMs < range.toUtcMs && it.endUtcMs > range.fromUtcMs }
        .map { ChartSleepSession(it.id, it.start.utcEpochMs, it.endUtcMs, it.stages, it.source) },
)
