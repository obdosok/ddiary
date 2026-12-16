package com.ddiary.ui.screen.chart

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.ui.chart.ChartLoadedRange
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

private const val ONE_MILLISECOND = 1L

internal val CHART_LOAD_FAILED = LogEventCode("ui.chart_load_failed")

internal fun logChartLoadFailure(
    logger: Logger,
    clock: Clock,
    traceId: TraceId,
    failure: Throwable,
) {
    logger.log(
        LogRecord(
            traceId = traceId,
            utcEpochMs = clock.nowUtcEpochMs(),
            severity = Severity.ERROR,
            eventCode = CHART_LOAD_FAILED,
            error = RedactedError.from(failure),
        ),
    )
}

/** Loads an older jumped or focused day through `:diary` (UI spec 0006, docs/specs/0006-ui-core.md). */
internal class ChartDayLoader(
    private val observeChartWindow: ObserveChartWindowUseCase,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    private var job: Job? = null
    private var generation = 0L

    fun cancel() {
        generation += 1
        job?.cancel()
        job = null
    }

    fun load(
        scope: CoroutineScope,
        range: ChartLoadedRange,
        onLoaded: (List<GlucoseReading>) -> Unit,
        onFailed: () -> Unit,
    ) {
        job?.cancel()
        val requestGeneration = ++generation
        val traceId = TraceId(idGenerator.nextId())
        val inclusiveTo = range.toUtcMs - ONE_MILLISECOND
        job = scope.launch {
            val failure = runCatching {
                observeChartWindow(range.fromUtcMs, inclusiveTo).collect { window ->
                    if (requestGeneration == generation) {
                        onLoaded(
                            window.readings.filter {
                                it.eventTime.utcEpochMs >= range.fromUtcMs &&
                                    it.eventTime.utcEpochMs < range.toUtcMs
                            },
                        )
                    }
                }
            }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null && requestGeneration == generation) {
                logChartLoadFailure(logger, clock, traceId, failure)
                onFailed()
            }
        }
    }
}
