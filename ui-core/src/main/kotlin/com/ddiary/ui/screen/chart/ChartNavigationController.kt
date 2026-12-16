package com.ddiary.ui.screen.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

private data class ChartDayLoadRequest(
    val loadedRange: ChartLoadedRange,
    val viewport: ChartViewport,
)

/**
 * Chart navigation for jump to date, focus time, day loads, and fullscreen (UI spec 0006): a day
 * older than the loaded range loads its day ±1 day through :diary while the old window stays
 * visible; a newer request cancels the older one; failures keep the old window for Retry.
 */
internal class ChartNavigationController(
    private val dependencies: ChartDependencies,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<ChartUiState>,
) {
    private val clock = dependencies.clock
    private val converter = dependencies.localDateTimeConverter
    private val loader = ChartDayLoader(
        observeChartWindow = dependencies.observeChartWindow,
        clock = dependencies.clock,
        idGenerator = dependencies.idGenerator,
        logger = dependencies.logger,
    )
    private var lastRequest: ChartDayLoadRequest? = null

    fun handle(action: ChartNavigationAction) {
        when (action) {
            is ChartNavigationAction.DatePickerVisibilityChanged -> state.update {
                it.copy(navigation = it.navigation.copy(datePickerVisible = action.visible))
            }
            is ChartNavigationAction.DateSelected -> {
                state.update { it.copy(navigation = it.navigation.copy(datePickerVisible = false)) }
                jumpToDay(action.date)
            }
            is ChartNavigationAction.FocusTime -> focusOn(action.utcMs)
            is ChartNavigationAction.FullscreenChanged -> state.update {
                it.copy(navigation = it.navigation.copy(fullscreen = action.visible))
            }
        }
    }

    fun jumpToDay(date: LocalDate) {
        val now = clock.nowUtcEpochMs()
        val today = chartLocalDateAt(now, clock.currentUtcOffsetSeconds())
        if (date > today) return
        val viewport = chartDayViewport(date, converter)
        val current = state.value
        val loadedRange = currentLoadedRange(now)
        val dayStart = chartStartOfDayUtcMs(date, converter)
        if (dayStart < loadedRange.fromUtcMs) {
            requestDayLoad(ChartDayLoadRequest(chartDayLoadedRange(date, converter), viewport))
        } else {
            val custom = current.navigation.customRange
            val customRange = current.navigation.loadedRange ?: loadedRange
            if (!custom) {
                loader.cancel()
                lastRequest = null
                applyLocalViewport(viewport, loadedRange)
            } else if (lastRequest?.loadedRange != customRange) {
                requestDayLoad(ChartDayLoadRequest(customRange, viewport))
            } else {
                applyLocalViewport(viewport, customRange)
            }
        }
    }

    fun focusOn(utcMs: Long) {
        val now = clock.nowUtcEpochMs()
        val current = state.value
        val loadedRange = currentLoadedRange(now)
        val spanMs = current.viewport?.spanMillis ?: ChartSpan.SIX_HOURS.millis
        if (utcMs < loadedRange.fromUtcMs) {
            val date = chartLocalDateAt(utcMs, clock.currentUtcOffsetSeconds())
            val dayRange = chartDayLoadedRange(date, converter)
            requestDayLoad(
                ChartDayLoadRequest(dayRange, ChartViewport.centredOn(utcMs, spanMs, dayRange)),
            )
            return
        }
        val viewport = ChartViewport.centredOn(utcMs, spanMs, loadedRange)
        val custom = current.navigation.customRange
        val customRange = current.navigation.loadedRange ?: loadedRange
        if (!custom) {
            loader.cancel()
            lastRequest = null
        } else if (lastRequest?.loadedRange != customRange) {
            requestDayLoad(ChartDayLoadRequest(customRange, viewport))
            return
        }
        applyLocalViewport(viewport, if (custom) customRange else loadedRange)
    }

    fun retryDayLoad(): Boolean {
        val request = lastRequest ?: return false
        requestDayLoad(request)
        return true
    }

    fun onReturnToNow(nowUtcMs: Long): Boolean {
        val current = state.value
        if (!current.navigation.customRange && lastRequest == null) return false
        loader.cancel()
        lastRequest = null
        val defaultRange = chartDefaultLoadedRange(nowUtcMs)
        state.update {
            it.copy(
                isLoading = false,
                loadError = false,
                navigation = it.navigation.copy(loadedRange = defaultRange, customRange = false),
            )
        }
        return true
    }

    fun currentLoadedRange(nowUtcMs: Long): ChartLoadedRange =
        state.value.navigation.loadedRange ?: chartDefaultLoadedRange(nowUtcMs)

    fun updateDisplayUnitIfDayLoadActive(unit: DisplayUnit): Boolean {
        val current = state.value
        val active = current.navigation.customRange || (lastRequest != null && current.isLoading)
        if (!active) return false
        state.update { latest ->
            if (latest.navigation.customRange || (lastRequest != null && latest.isLoading)) {
                latest.copy(displayUnit = unit)
            } else {
                latest
            }
        }
        return true
    }

    private fun applyLocalViewport(viewport: ChartViewport, loadedRange: ChartLoadedRange) {
        state.update { currentState ->
            currentState.copy(
                span = ChartSpan.matching(viewport.spanMillis),
                viewport = viewport,
                followingNow = false,
                emptyState = chartEmptyStateForViewport(viewport, currentState),
                isLoading = false,
                loadError = false,
                navigation = currentState.navigation.copy(loadedRange = loadedRange),
            )
        }
    }

    private fun requestDayLoad(request: ChartDayLoadRequest) {
        lastRequest = request
        state.update { it.copy(isLoading = true, loadError = false) }
        loader.load(
            scope = scope,
            range = request.loadedRange,
            onLoaded = { readings ->
                if (lastRequest === request) {
                    state.update { current ->
                        val points = readings.map(ChartPoint::from)
                        val hasReading = points.any {
                            it.utcMs in request.viewport.startUtcMs..request.viewport.endUtcMs
                        }
                        val emptyState = when {
                            hasReading -> null
                            current.emptyState == ChartEmptyState.NO_DATA_SOURCE ->
                                ChartEmptyState.NO_DATA_SOURCE
                            else -> ChartEmptyState.NO_READINGS_IN_WINDOW
                        }
                        current.copy(
                            span = ChartSpan.matching(request.viewport.spanMillis),
                            viewport = request.viewport,
                            followingNow = false,
                            points = points,
                            emptyState = emptyState,
                            isLoading = false,
                            loadError = false,
                            navigation = current.navigation.copy(
                                loadedRange = request.loadedRange,
                                customRange = true,
                            ),
                        )
                    }
                }
            },
            onFailed = {
                if (lastRequest === request) {
                    state.update { it.copy(isLoading = false, loadError = true) }
                }
            },
        )
    }
}
