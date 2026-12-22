package com.ddiary.ui.chart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryTheme

/** The strip of the content's viewport, or `null` when the loaded range holds no sleep. */
@Composable
internal fun rememberChartSleepStrip(content: ChartCanvasState): ChartSleepStripState? =
    remember(content.sleep, content.viewport) { chartSleepStrip(content.sleep, content.viewport) }

/** Bar targets in plot space: [ChartMarkerTarget.Sleep.x] is the bar start, `y` the strip centre. */
internal fun chartSleepTargets(
    strip: ChartSleepStripState,
    plotWidth: Float,
    stripTop: Float,
    stripHeight: Float,
): List<ChartMarkerTarget.Sleep> = strip.bars.map { bar ->
    ChartMarkerTarget.Sleep(bar = bar, x = bar.startFraction * plotWidth, y = stripTop + stripHeight / 2f)
}

/** The strip's top edge in plot space: under the activity band when it is present. */
internal fun chartSleepStripTop(plotHeight: Float, activityBandHeightPx: Float, bandPresent: Boolean): Float =
    plotHeight + if (bandPresent) activityBandHeightPx else 0f

@Composable
internal fun rememberChartSleepTargets(
    content: ChartCanvasState,
    geometry: ChartGeometry?,
): List<ChartMarkerTarget.Sleep> {
    val strip = rememberChartSleepStrip(content)
    val density = LocalDensity.current
    val stripHeightPx = with(density) { CHART_SLEEP_STRIP_HEIGHT_DP.dp.toPx() }
    val bandHeightPx = with(density) { CHART_ACTIVITY_BAND_HEIGHT_DP.dp.toPx() }
    val bandPresent = !content.activity.isEmpty
    return remember(strip, geometry, stripHeightPx, bandHeightPx, bandPresent) {
        if (strip == null || geometry == null) {
            emptyList()
        } else {
            val top = chartSleepStripTop(geometry.size.height, bandHeightPx, bandPresent)
            chartSleepTargets(strip, geometry.size.width, top, stripHeightPx)
        }
    }
}

/** The bars under a plot-space tap, as targets; empty without a strip. */
internal fun chartSleepTapHits(
    sleep: ChartSleepStripState?,
    geometry: ChartGeometry?,
    point: ChartTapPoint,
    bandPresent: Boolean,
): List<ChartMarkerTarget.Sleep> {
    if (sleep == null || geometry == null) return emptyList()
    val top = chartSleepStripTop(geometry.size.height, point.activityBandHeightPx, bandPresent)
    val hits = chartSleepBarHits(sleep, ChartSleepArea(geometry.size.width, top, point.sleepTouchPx), point.x, point.y)
    return chartSleepTargets(sleep.copy(bars = hits), geometry.size.width, top, point.sleepStripHeightPx)
}

/** What the canvas draws and says for the strip: its painter input and its accessibility sentence. */
internal data class ChartSleepRender(val visual: ChartSleepVisual?, val summary: String)

@Composable
internal fun rememberChartSleepRender(content: ChartCanvasState): ChartSleepRender {
    val strip = rememberChartSleepStrip(content) ?: return ChartSleepRender(null, "")
    val summary = if (strip.hasStages) {
        " " + chartSleepLegend(content.formatting.locale, chartSleepLabels())
    } else {
        ""
    }
    return ChartSleepRender(ChartSleepVisual(strip, DdiaryTheme.dataColors.dataSleep), summary)
}
