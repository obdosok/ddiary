package com.ddiary.ui.screen.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.TraceId
import com.ddiary.diary.ChartWindow
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartEvent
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
private val DEFAULT_SPAN_MS = ChartSpan.SIX_HOURS.millis

/**
 * State holder of the glucose chart: observes the 3 loaded days of readings, the display unit, and
 * the viewport; chips and Now return to now, while pan, zoom, and minimap taps stop following
 * unless the window still ends at now (UI spec 0006).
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
    private val navigation = ChartNavigationController(dependencies, viewModelScope, mutableState)

    val state: StateFlow<ChartUiState> = mutableState.asStateFlow()

    init {
        observeWindow()
    }

    fun onChartNavigation(action: ChartNavigationAction) = navigation.handle(action)

    fun selectSpan(span: ChartSpan) {
        val now = clock.nowUtcEpochMs()
        navigation.onReturnToNow(now)
        mutableState.update {
            it.copy(
                span = span,
                viewport = ChartViewport.endingAt(now, span),
                followingNow = true,
                loadError = false,
            )
        }
        observeWindow()
    }

    fun onRetryLoad() {
        if (navigation.retryDayLoad()) return
        observeWindow()
    }

    fun onPan(deltaMs: Long) {
        val now = clock.nowUtcEpochMs()
        val current = mutableState.value.viewport ?: return
        applyViewport(current.panBy(deltaMs, navigation.currentLoadedRange(now)), now)
    }

    fun onZoom(factor: Double, anchorUtcMs: Long) {
        val now = clock.nowUtcEpochMs()
        val current = mutableState.value.viewport ?: return
        applyViewport(current.zoomBy(factor, anchorUtcMs, navigation.currentLoadedRange(now)), now)
    }

    fun onNow() {
        val now = clock.nowUtcEpochMs()
        val spanMs = mutableState.value.viewport?.spanMillis ?: DEFAULT_SPAN_MS
        val returnedToNow = navigation.onReturnToNow(now)
        applyViewport(ChartViewport.endingAt(now, spanMs), now)
        if (returnedToNow) observeWindow()
    }

    fun onMinimapTap(utcMs: Long) {
        val now = clock.nowUtcEpochMs()
        val current = mutableState.value.viewport ?: return
        val loadedRange = navigation.currentLoadedRange(now)
        applyViewport(ChartViewport.centredOn(utcMs, current.spanMillis, loadedRange), now)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeWindow() {
        observationJob?.cancel()
        val generation = ++observationGeneration
        val now = clock.nowUtcEpochMs()
        val traceId = TraceId(idGenerator.nextId())
        mutableState.update {
            it.copy(
                isLoading = true,
                loadError = false,
            )
        }
        val fromUtcMs = now - LOADED_WINDOW_MS
        observationJob = viewModelScope.launch {
            val failure = runCatching {
                combine(
                    // The upper bound stays open (saturating the closed-window widening in the range
                    // read) so readings arriving after the subscription reach the following window;
                    // the state holder keeps only the 3 loaded days.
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
                logChartLoadFailure(logger, clock, traceId, failure)
                mutableState.update { it.copy(isLoading = false, loadError = true) }
            }
        }
    }

    private fun applyObservation(generation: Long, observation: ChartObservation) {
        if (generation != observationGeneration) return
        if (navigation.updateDisplayUnitIfDayLoadActive(observation.displayUnit)) return
        val now = clock.nowUtcEpochMs()
        val current = mutableState.value
        val spanMs = current.viewport?.spanMillis ?: DEFAULT_SPAN_MS
        val viewport = if (current.followingNow) {
            ChartViewport.endingAt(now, spanMs)
        } else {
            current.viewport?.panBy(deltaMs = 0L, nowUtcMs = now)
                ?: ChartViewport.endingAt(now, DEFAULT_SPAN_MS)
        }
        val loadedFrom = now - LOADED_WINDOW_MS
        val points = observation.window.readings
            .filter { it.eventTime.utcEpochMs in loadedFrom..now }
            .map(ChartPoint::from)
        val events = chartEvents(observation.window, loadedFrom, now)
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
                    span = ChartSpan.matching(viewport.spanMillis),
                    viewport = viewport,
                    followingNow = state.followingNow && viewport.endUtcMs == now,
                    displayUnit = observation.displayUnit,
                    points = points,
                    events = events,
                    emptyState = emptyState,
                    isLoading = false,
                    loadError = false,
                    navigation = state.navigation.copy(
                        loadedRange = ChartLoadedRange(loadedFrom, now),
                        customRange = false,
                    ),
                )
            }
        }
    }

    private fun applyViewport(viewport: ChartViewport, now: Long) {
        mutableState.update { state ->
            val hasVisibleReading = state.points.any {
                it.utcMs in viewport.startUtcMs..viewport.endUtcMs
            }
            val emptyState = when {
                hasVisibleReading -> null
                state.points.isEmpty() && state.emptyState == ChartEmptyState.NO_DATA_SOURCE ->
                    ChartEmptyState.NO_DATA_SOURCE
                state.isLoading -> state.emptyState
                else -> ChartEmptyState.NO_READINGS_IN_WINDOW
            }
            state.copy(
                span = ChartSpan.matching(viewport.spanMillis),
                viewport = viewport,
                followingNow = viewport.endUtcMs == now,
                emptyState = emptyState,
            )
        }
    }
}

private data class ChartObservation(
    val window: ChartWindow,
    val displayUnit: DisplayUnit,
    val hasAnyReadings: Boolean?,
)

private fun chartEvents(window: ChartWindow, loadedFrom: Long, now: Long): List<ChartEvent> {
    val doses = window.doses.filterNot { it.isAirShot }.map { record -> ChartEvent.from(record) }
    val meals = window.meals.map { record -> ChartEvent.from(record) }
    return (doses + meals)
        .filter { it.utcMs in loadedFrom..now }
        .sortedWith(compareBy<ChartEvent> { it.utcMs }.thenBy { it.id })
}
