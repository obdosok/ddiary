package com.ddiary.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.math.roundToLong

private const val MINIMAP_MIN_MG_DL = 40.0
private const val MINIMAP_MAX_MG_DL = 300.0
private const val MINIMAP_LINE_WIDTH_DP = 1.5f
private const val MINIMAP_FRAME_STROKE_DP = 2
private const val MINIMAP_FRAME_INSET_DP = 2
private const val ZERO_FRACTION = 0f
private const val ONE_FRACTION = 1f

/** Inputs of the minimap: the 3 loaded days of points, the visible window, and their time range. */
data class ChartMinimapState(
    val points: List<ChartPoint>,
    val viewport: ChartViewport,
    val loadedFromUtcMs: Long,
    val loadedToUtcMs: Long,
) {
    init {
        require(loadedToUtcMs > loadedFromUtcMs) { "Minimap range must have a positive length" }
    }
}

internal fun chartMinimapUtcMs(fraction: Float, loadedFromUtcMs: Long, loadedToUtcMs: Long): Long {
    val clamped = fraction.coerceIn(ZERO_FRACTION, ONE_FRACTION)
    val elapsed = (loadedToUtcMs - loadedFromUtcMs).toDouble() * clamped
    return loadedFromUtcMs + elapsed.roundToLong()
}

internal fun chartMinimapFraction(utcMs: Long, loadedFromUtcMs: Long, loadedToUtcMs: Long): Float {
    val span = loadedToUtcMs - loadedFromUtcMs
    return ((utcMs - loadedFromUtcMs).toDouble() / span).toFloat().coerceIn(ZERO_FRACTION, ONE_FRACTION)
}

/**
 * Minimap strip under the chart: the 3 loaded days as a mini line, the visible window as a frame,
 * and a tap that moves the window there (UI spec 0006).
 */
@Composable
fun chartMinimap(
    state: ChartMinimapState,
    onTap: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lineColor = DdiaryTheme.dataColors.dataGlucose
    val frameColor = MaterialTheme.colorScheme.onSurface
    val label = stringResource(R.string.chart_minimap)
    val currentOnTap by rememberUpdatedState(onTap)
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .onSizeChanged { size = it }
            .semantics { contentDescription = label }
            .pointerInput(state.loadedFromUtcMs, state.loadedToUtcMs) {
                detectTapGestures { offset ->
                    if (size.width > 0) {
                        val fraction = offset.x / size.width
                        currentOnTap(
                            chartMinimapUtcMs(fraction, state.loadedFromUtcMs, state.loadedToUtcMs),
                        )
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val lineWidth = MINIMAP_LINE_WIDTH_DP.dp.toPx()
            drawMinimapLine(
                points = state.points,
                loadedFromUtcMs = state.loadedFromUtcMs,
                loadedToUtcMs = state.loadedToUtcMs,
                color = lineColor,
                strokeWidth = lineWidth,
            )
            val stroke = MINIMAP_FRAME_STROKE_DP.dp.toPx()
            val inset = MINIMAP_FRAME_INSET_DP.dp.toPx()
            val startX = chartMinimapFraction(
                state.viewport.startUtcMs,
                state.loadedFromUtcMs,
                state.loadedToUtcMs,
            ) * this.size.width
            val endX = chartMinimapFraction(
                state.viewport.endUtcMs,
                state.loadedFromUtcMs,
                state.loadedToUtcMs,
            ) * this.size.width
            val frameWidth = (endX - startX).coerceAtLeast(stroke)
            drawRect(
                color = frameColor,
                topLeft = Offset(startX, inset),
                size = Size(frameWidth, (this.size.height - 2 * inset).coerceAtLeast(stroke)),
                style = Stroke(width = stroke),
            )
        }
    }
}

private fun DrawScope.drawMinimapLine(
    points: List<ChartPoint>,
    loadedFromUtcMs: Long,
    loadedToUtcMs: Long,
    color: Color,
    strokeWidth: Float,
) {
    val visible = points.filter {
        it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
            !it.isManual &&
            it.utcMs in loadedFromUtcMs..loadedToUtcMs
    }
    for (strand in visible.groupBy { it.strand }.values) {
        val sorted = strand.sortedBy { it.utcMs }
        if (sorted.size < 2) continue
        val path = Path()
        sorted.forEachIndexed { index, point ->
            val x = chartMinimapFraction(point.utcMs, loadedFromUtcMs, loadedToUtcMs) * size.width
            val y = minimapY(point.value.mgDl, size.height)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun minimapY(mgDl: Double, height: Float): Float {
    val clamped = mgDl.coerceIn(MINIMAP_MIN_MG_DL, MINIMAP_MAX_MG_DL)
    val fraction = ((clamped - MINIMAP_MIN_MG_DL) / (MINIMAP_MAX_MG_DL - MINIMAP_MIN_MG_DL)).toFloat()
    return height - fraction * height
}
