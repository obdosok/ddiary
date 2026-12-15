package com.ddiary.ui.chart

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToLong

private const val ONE_ZOOM = 1f
private const val ZERO_OFFSET = 0f

/**
 * One-finger pan and pinch zoom over the plot area. The long-press readout consumes its drag once
 * the long press is active, so a quick drag pans and a hold still opens the readout (UI spec 0006).
 */
@Composable
internal fun rememberChartPanZoomModifier(
    viewport: ChartViewport,
    gutters: ChartGutters,
    size: IntSize,
    callbacks: ChartNavigationCallbacks,
): Modifier {
    val latestViewport by rememberUpdatedState(viewport)
    val latestGutters by rememberUpdatedState(gutters)
    val latestSize by rememberUpdatedState(size)
    val latestCallbacks by rememberUpdatedState(callbacks)
    if (callbacks.onPan == null && callbacks.onZoom == null) return Modifier
    return Modifier.pointerInput(Unit) {
        detectTransformGestures { centroid, pan, zoom, _ ->
            val currentSize = latestSize
            val currentGutters = latestGutters
            val plotWidth = currentSize.width - currentGutters.left - currentGutters.right
            if (plotWidth <= ZERO_OFFSET) return@detectTransformGestures
            val currentViewport = latestViewport
            latestCallbacks.onPan?.let { onPan ->
                if (pan.x != ZERO_OFFSET) {
                    val deltaMs = (-(pan.x / plotWidth) * currentViewport.spanMillis).roundToLong()
                    if (deltaMs != 0L) onPan(deltaMs)
                }
            }
            latestCallbacks.onZoom?.let { onZoom ->
                if (zoom != ONE_ZOOM) {
                    val plotX = (centroid.x - currentGutters.left).coerceIn(ZERO_OFFSET, plotWidth)
                    val fraction = plotX / plotWidth
                    val anchorUtcMs = currentViewport.startUtcMs +
                        (fraction * currentViewport.spanMillis).roundToLong()
                    onZoom(1.0 / zoom.toDouble(), anchorUtcMs)
                }
            }
        }
    }
}
