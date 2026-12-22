package com.ddiary.ui.chart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

private const val LEFT_GUTTER_BASE_DP = 32f
private const val LEFT_GUTTER_GAP_DP = 8f
private const val RIGHT_GUTTER_DP = 8f
private const val TOP_GUTTER_BASE_DP = 10f
private const val TOP_GUTTER_GAP_DP = 4f
private const val BOTTOM_GUTTER_BASE_DP = 16f
private const val BOTTOM_GUTTER_GAP_DP = 6f

internal const val CHART_MIN_HEIGHT_DP = 160

/** Canvas minimum: the band's strip is added so the glucose plot keeps 124 dp (UI spec 0018, Height budget). */
internal fun chartCanvasMinHeightDp(bandPresent: Boolean): Int =
    CHART_MIN_HEIGHT_DP + if (bandPresent) CHART_ACTIVITY_BAND_HEIGHT_DP else 0

/**
 * Pixel gutters around the plot area for axis and edge labels. [bottom] includes the [band] strip of the
 * activity band and the [sleep] strip (0 when absent), which sit above the axis labels (sleep last). A forecast
 * takes no gutter: it is drawn on the plot's own time axis (UI spec 0016).
 */
internal data class ChartGutters(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val band: Float = 0f,
    val sleep: Float = 0f,
)

internal fun chartGutters(
    density: Density,
    bandPresent: Boolean = false,
    sleepPresent: Boolean = false,
): ChartGutters = with(density) {
    val scale = fontScale
    val band = if (bandPresent) CHART_ACTIVITY_BAND_HEIGHT_DP.dp.toPx() else 0f
    val sleep = if (sleepPresent) CHART_SLEEP_STRIP_HEIGHT_DP.dp.toPx() else 0f
    ChartGutters(
        left = (LEFT_GUTTER_BASE_DP * scale + LEFT_GUTTER_GAP_DP).dp.toPx(),
        top = (TOP_GUTTER_BASE_DP * scale + TOP_GUTTER_GAP_DP).dp.toPx(),
        right = RIGHT_GUTTER_DP.dp.toPx(),
        bottom = (BOTTOM_GUTTER_BASE_DP * scale + BOTTOM_GUTTER_GAP_DP).dp.toPx() + band + sleep,
        band = band,
        sleep = sleep,
    )
}

/** Gutters of the content: the activity strip only with the band, the sleep strip only with sleep (fullscreen only). */
@Composable
internal fun rememberChartGutters(content: ChartCanvasState): ChartGutters {
    val density = LocalDensity.current
    val bandPresent = !content.activity.isEmpty
    val sleepPresent = !content.sleep.isEmpty
    return remember(density, bandPresent, sleepPresent) { chartGutters(density, bandPresent, sleepPresent) }
}

internal fun chartGeometry(size: IntSize, gutters: ChartGutters, content: ChartCanvasState): ChartGeometry? {
    val width = size.width - gutters.left - gutters.right
    val height = size.height - gutters.top - gutters.bottom
    if (width <= 0f || height <= 0f) return null
    return ChartGeometry(
        size = ChartSize(width = width, height = height),
        viewport = content.viewport,
        points = content.points,
        formatting = content.formatting,
        offsetSecondsAt = content.offsetSecondsAt,
    )
}
