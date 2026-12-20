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

private const val FORECAST_MAX_SHARE = 0.3f

internal const val CHART_MIN_HEIGHT_DP = 160

/** Pixel gutters around the plot area for axis and edge labels. */
internal data class ChartGutters(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val forecast: Float = 0f,
)

internal fun chartGutters(density: Density): ChartGutters = with(density) {
    val scale = fontScale
    ChartGutters(
        left = (LEFT_GUTTER_BASE_DP * scale + LEFT_GUTTER_GAP_DP).dp.toPx(),
        top = (TOP_GUTTER_BASE_DP * scale + TOP_GUTTER_GAP_DP).dp.toPx(),
        right = RIGHT_GUTTER_DP.dp.toPx(),
        bottom = (BOTTOM_GUTTER_BASE_DP * scale + BOTTOM_GUTTER_GAP_DP).dp.toPx(),
    )
}

/** Gutters with the forecast pane (if any) folded into the right gutter, so every plot-width user agrees. */
internal fun chartGuttersFor(density: Density, size: IntSize, content: ChartCanvasState): ChartGutters {
    val base = chartGutters(density)
    val extend = content.forecastExtendMs
    val plot = size.width - base.left - base.right
    if (extend <= 0L || plot <= 0f) return base
    val span = content.viewport.spanMillis
    val share = minOf(extend.toFloat() / (span + extend), FORECAST_MAX_SHARE)
    val pane = plot * share
    return base.copy(right = base.right + pane, forecast = pane)
}

@Composable
internal fun rememberChartGutters(size: IntSize, content: ChartCanvasState): ChartGutters {
    val density = LocalDensity.current
    return remember(density, size, content.viewport, content.forecastExtendMs) {
        chartGuttersFor(density, size, content)
    }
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
