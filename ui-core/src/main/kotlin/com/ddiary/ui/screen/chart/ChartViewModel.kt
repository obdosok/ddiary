package com.ddiary.ui.screen.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.ChartWindow
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val LOADED_WINDOW_MS = ChartSpan.THREE_DAYS.millis
private val CHART_LOAD_FAILED = LogEventCode("ui.chart_load_failed")

/**
 * State holder of the glucose chart: observes the 3 loaded days of readings, the display unit, and
 * the following viewport; a chip sets the span and returns the window to now (UI spec 0006).
 */
class ChartViewModel(private val dependencies: ChartDependencies) : ViewModel() {
    private val observeChartWindow = dependencies.observeChartWindow
    private val observeReadings = dependencies.observeReadings
    private val observeDisplayUnit = dependencies.observeDisplayUnit
    private val idGenerator = dependencies.idGenerator
    private val logger = dependencies.logger
    private val clock = dependencies.clock
    private val mutableState = MutableStateFlow(
        ChartUiState(
            span = ChartSpan.SIX_HOURS,
            viewport = ChartViewport.endingAt(clock.nowUtcEpochMs(), ChartSpan.SIX_HOURS),
        ),
    )
    private var observationJob: Job? = null
    private var observationGeneration = 0L

    val state: StateFlow<ChartUiState> = mutableState.asStateFlow()

    init {
        observeWindow()
    }

    fun selectSpan(span: ChartSpan) {
        val now = clock.nowUtcEpochMs()
        mutableState.update {
            it.copy(
                span = span,
                viewport = ChartViewport.endingAt(now, span),
                loadError = false,
            )
        }
        observeWindow()
    }

    fun onRetryLoad() {
        observeWindow()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeWindow() {
        observationJob?.cancel()
        val generation = ++observationGeneration
        val now = clock.nowUtcEpochMs()
        val span = mutableState.value.span
        val traceId = TraceId(idGenerator.nextId())
        mutableState.update {
            it.copy(
                viewport = ChartViewport.endingAt(now, span),
                isLoading = true,
                loadError = false,
            )
        }
        val fromUtcMs = now - LOADED_WINDOW_MS
        observationJob = viewModelScope.launch {
            val failure = runCatching {
                combine(
                    // The upper bound stays open so readings arriving after the subscription reach
                    // the following window; the state holder keeps only the 3 loaded days.
                    observeChartWindow(fromUtcMs, Long.MAX_VALUE),
                    observeDisplayUnit(),
                ) { window, unit -> window to unit }
                    .flatMapLatest { (window, unit) ->
                        if (window.readings.isEmpty()) {
                            observeReadings().map { allReadings ->
                                ChartObservation(window, unit, hasAnyReadings = allReadings.isNotEmpty())
                            }
                        } else {
                            flowOf(ChartObservation(window, unit, hasAnyReadings = null))
                        }
                    }
                    .collect { observation -> applyObservation(generation, observation) }
            }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null && generation == observationGeneration) {
                logLoadFailure(traceId, failure)
                mutableState.update { it.copy(isLoading = false, loadError = true) }
            }
        }
    }

    private fun applyObservation(generation: Long, observation: ChartObservation) {
        if (generation != observationGeneration) return
        val now = clock.nowUtcEpochMs()
        val span = mutableState.value.span
        val viewport = ChartViewport.endingAt(now, span)
        val loadedFrom = now - LOADED_WINDOW_MS
        val points = observation.window.readings
            .filter { it.eventTime.utcEpochMs in loadedFrom..now }
            .map(ChartPoint::from)
        val hasWindowReading = points.any { it.utcMs in viewport.startUtcMs..viewport.endUtcMs }
        val emptyState = when {
            hasWindowReading -> null
            observation.hasAnyReadings == false -> ChartEmptyState.NO_DATA_SOURCE
            else -> ChartEmptyState.NO_READINGS_IN_WINDOW
        }
        mutableState.update { state ->
            if (generation != observationGeneration) {
                state
            } else {
                state.copy(
                    viewport = viewport,
                    displayUnit = observation.displayUnit,
                    points = points,
                    emptyState = emptyState,
                    isLoading = false,
                    loadError = false,
                )
            }
        }
    }

    private fun logLoadFailure(traceId: TraceId, failure: Throwable) {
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
}

private data class ChartObservation(
    val window: ChartWindow,
    val displayUnit: DisplayUnit,
    val hasAnyReadings: Boolean?,
)
