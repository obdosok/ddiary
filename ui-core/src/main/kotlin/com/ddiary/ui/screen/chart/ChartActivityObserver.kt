package com.ddiary.ui.screen.chart

import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.ActivityWindow
import com.ddiary.ui.chart.ChartActivityData
import com.ddiary.ui.chart.ChartActivitySample
import com.ddiary.ui.chart.ChartActivitySession
import com.ddiary.ui.chart.ChartLoadedRange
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

internal val CHART_ACTIVITY_LOAD_FAILED = LogEventCode("ui.chart_activity_load_failed")

private data class ActivityRangeKey(val range: ChartLoadedRange, val following: Boolean)

/**
 * Observes the activity of the chart's loaded range for the band (UI spec 0018). The range follows
 * the glucose window: the default window has an open upper bound so new minutes reach the band, a
 * jumped day is bounded by its loaded range. A read failure is logged without any value and leaves
 * the band absent; it never touches the glucose state.
 */
internal class ChartActivityObserver(
    private val dependencies: ChartDependencies,
    private val state: MutableStateFlow<ChartUiState>,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        state
            .map { current ->
                val range = current.navigation.loadedRange
                    ?: chartDefaultLoadedRange(dependencies.clock.nowUtcEpochMs())
                ActivityRangeKey(range, following = !current.navigation.customRange)
            }
            .distinctUntilChanged()
            .flatMapLatest { key -> observe(key) }
            .launchIn(scope)
    }

    private fun observe(key: ActivityRangeKey) = flow {
        val upper = if (key.following) Long.MAX_VALUE else key.range.toUtcMs - 1
        val failure = runCatching {
            emitAll(
                dependencies.observeActivityWindow(key.range.fromUtcMs..upper).map { window ->
                    state.update { it.copy(activity = window.toChartActivity(key.range)) }
                },
            )
        }.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        if (failure != null) {
            logFailure(failure)
            state.update { it.copy(activity = ChartActivityData()) }
        }
    }

    private fun logFailure(failure: Throwable) {
        dependencies.logger.log(
            LogRecord(
                traceId = TraceId(dependencies.idGenerator.nextId()),
                utcEpochMs = dependencies.clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = CHART_ACTIVITY_LOAD_FAILED,
                error = RedactedError.from(failure),
            ),
        )
    }
}

/** Keeps the samples whose minute lies in [range] and the sessions overlapping it. */
internal fun ActivityWindow.toChartActivity(range: ChartLoadedRange): ChartActivityData = ChartActivityData(
    samples = samples
        .filter { it.minuteStart.utcEpochMs >= range.fromUtcMs && it.minuteStart.utcEpochMs < range.toUtcMs }
        .map { ChartActivitySample(it.metric, it.minuteStart.utcEpochMs, it.value) },
    sessions = sessions
        .filter { it.start.utcEpochMs < range.toUtcMs && it.endUtcMs > range.fromUtcMs }
        .map {
            ChartActivitySession(it.id, it.start.utcEpochMs, it.endUtcMs, it.type, it.intensity, it.source)
        },
)
