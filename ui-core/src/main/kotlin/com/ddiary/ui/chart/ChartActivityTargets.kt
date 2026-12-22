package com.ddiary.ui.chart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryTheme

/** The band of the content's viewport, or `null` when the loaded range holds no activity. */
@Composable
internal fun rememberChartActivityBand(content: ChartCanvasState): ChartActivityBandState? =
    remember(content.activity, content.viewport) { chartActivityBand(content.activity, content.viewport) }

/** Span targets in plot space: [ChartMarkerTarget.Activity.x] is the span start, `y` the band centre. */
internal fun chartActivityTargets(
    band: ChartActivityBandState,
    plotWidth: Float,
    bandTop: Float,
    bandHeight: Float,
): List<ChartMarkerTarget.Activity> = band.spans.map { span ->
    ChartMarkerTarget.Activity(
        span = span,
        x = span.startFraction * plotWidth,
        y = bandTop + bandHeight / 2f,
    )
}

@Composable
internal fun rememberChartActivityTargets(
    content: ChartCanvasState,
    geometry: ChartGeometry?,
): List<ChartMarkerTarget.Activity> {
    val band = rememberChartActivityBand(content)
    val bandHeightPx = with(LocalDensity.current) { CHART_ACTIVITY_BAND_HEIGHT_DP.dp.toPx() }
    return remember(band, geometry, bandHeightPx) {
        if (band == null || geometry == null) {
            emptyList()
        } else {
            chartActivityTargets(band, geometry.size.width, geometry.size.height, bandHeightPx)
        }
    }
}

/** Marker hits first; a tap that hits no marker falls through to the spans and sleep bars under the finger. */
internal fun chartTapHits(
    markerTargets: List<ChartMarkerTarget>,
    activity: ChartActivityBandState?,
    geometry: ChartGeometry?,
    point: ChartTapPoint,
    sleep: ChartSleepStripState? = null,
): List<ChartMarkerTarget> {
    val markerHits = chartMarkerHits(markerTargets, point.x, point.y, point.markerHalfExtentPx)
    if (markerHits.isNotEmpty() || geometry == null) return markerHits
    val spanTargets = activity?.let { band ->
        val strip = ChartActivityStrip(geometry.size.width, geometry.size.height, point.activityTouchPx)
        chartActivityTargets(
            band = band.copy(spans = chartActivitySpanHits(band, strip, point.x, point.y)),
            plotWidth = geometry.size.width,
            bandTop = geometry.size.height,
            bandHeight = point.activityBandHeightPx,
        )
    }.orEmpty()
    return spanTargets + chartSleepTapHits(sleep, geometry, point, bandPresent = activity != null)
}

/** A plot-space tap with the pixel sizes of the marker and activity touch areas. */
internal data class ChartTapPoint(
    val x: Float,
    val y: Float,
    val markerHalfExtentPx: Float,
    val activityTouchPx: Float,
    val activityBandHeightPx: Float,
    val sleepTouchPx: Float = 0f,
    val sleepStripHeightPx: Float = 0f,
)

/** What the canvas draws and says for the band: its painter input and its accessibility sentence. */
internal data class ChartActivityRender(val visual: ChartActivityVisual?, val summary: String)

@Composable
internal fun rememberChartActivityRender(content: ChartCanvasState): ChartActivityRender {
    val band = rememberChartActivityBand(content) ?: return ChartActivityRender(null, "")
    val labels = chartActivityLabels()
    return ChartActivityRender(
        visual = ChartActivityVisual(band, DdiaryTheme.dataColors.dataActivity, labels),
        summary = " " + chartActivityBandDescription(band, content.formatting.locale, labels),
    )
}
