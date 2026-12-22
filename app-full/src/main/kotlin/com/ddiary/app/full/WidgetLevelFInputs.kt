package com.ddiary.app.full

import com.ddiary.diary.DataChange
import com.ddiary.model.ModelSnapshot
import com.ddiary.platform.widget.WidgetExtension
import com.ddiary.platform.widget.WidgetForecast
import com.ddiary.platform.widget.WidgetForecastPoint
import com.ddiary.ui.full.forecast.ForecastUiState
import com.ddiary.ui.full.widget.WidgetBolus
import com.ddiary.ui.full.widget.WidgetLevelFLabels
import com.ddiary.ui.full.widget.widgetForecastPoints
import com.ddiary.ui.full.widget.widgetInsulinLine
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** The reads one widget update makes for Level F; fakes stand in for the provider and the model in tests. */
internal class WidgetLevelFInputs(
    val forecast: () -> ForecastState,
    val snapshotAt: suspend (timeMs: Long, utcOffsetSeconds: Int) -> ModelSnapshot,
    val nowMs: () -> Long,
    val utcOffsetSeconds: () -> Int,
)

/**
 * [base] plus the Level F forecast and insulin line (UI spec 0015 section 2). A failed snapshot gives "IOB — · COB —";
 * only cancellation and errors of the runtime propagate.
 */
internal suspend fun withWidgetLevelF(
    base: WidgetExtension,
    inputs: WidgetLevelFInputs,
    labels: WidgetLevelFLabels,
): WidgetExtension {
    val nowMs = inputs.nowMs()
    val outcome = runCatching { inputs.snapshotAt(nowMs, inputs.utcOffsetSeconds()) }
    val failure = outcome.exceptionOrNull()
    if (failure is CancellationException || failure is Error) throw failure
    val snapshot = outcome.getOrNull()
    val doses = snapshot?.bolusDoses.orEmpty().map { WidgetBolus(it.timeMs, it.units) }
    return base.copy(
        extraText = widgetInsulinLine(snapshot?.iobUnits, snapshot?.cobGrams, doses, nowMs, labels),
        forecast = widgetForecast(inputs.forecast(), nowMs, labels),
    )
}

/** Points of an `OK` result in the next hour, or none: loading, failed, stale, insufficient or fewer than two. */
internal fun widgetForecast(state: ForecastState, nowMs: Long, labels: WidgetLevelFLabels): WidgetForecast? {
    val points = (state.toForecastUiState() as? ForecastUiState.Success)?.points.orEmpty()
    val drawn = widgetForecastPoints(points, nowMs)
    return drawn.takeIf { it.isNotEmpty() }?.let { shown ->
        WidgetForecast(
            points = shown.map { WidgetForecastPoint(it.timeMs, it.mgDl, it.lowMgDl, it.highMgDl) },
            caption = labels.forecastCaption,
            shortCaption = labels.forecastCaptionShort,
        )
    }
}

/**
 * Signals that the widget's Level F content changed: a new forecast result, or an insulin or meal change. The
 * refresh only reads, so it never produces a signal itself.
 */
internal fun widgetLevelFTriggers(forecast: Flow<ForecastState>, changes: Flow<DataChange>): Flow<Unit> = merge(
    forecast.map { (it as? ForecastState.Ready)?.result }.distinctUntilChanged().map { },
    changes.filter { it == DataChange.INSULIN || it == DataChange.MEAL }.map { },
)
