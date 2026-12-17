package com.ddiary.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.extension.ChartLineStyle
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTheme
import com.ddiary.ui.theme.DdiaryTypography
import kotlin.math.abs
import kotlin.math.roundToLong

private const val MINIMAP_MIDNIGHT_ALPHA = 0.55f
private const val ZERO_FRACTION = 0f
private const val ONE_FRACTION = 1f
private const val ZERO = 0f

/** Inputs of the minimap: the loaded window of points, events, viewport, and formatting. */
data class ChartMinimapState(
    val points: List<ChartPoint>,
    val viewport: ChartViewport,
    val loadedFromUtcMs: Long,
    val loadedToUtcMs: Long,
    val formatting: ChartFormatting,
    val offsetSecondsAt: (Long) -> Int,
    val events: List<ChartEvent> = emptyList(),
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

private enum class MinimapMove { WAIT, DRAG, IGNORE }

/**
 * Minimap strip under the chart: the loaded window as a mini line with meal and insulin marks
 * and local-midnight lines, the visible window as a frame, a tap that moves the window there, and
 * a horizontal drag of the frame that pans the main chart (UI spec 0006).
 */
@Composable
fun chartMinimap(
    state: ChartMinimapState,
    onTap: (Long) -> Unit,
    modifier: Modifier = Modifier,
    lineStyle: ((ChartPoint) -> ChartLineStyle)? = null,
    onPan: ((Long) -> Unit)? = null,
) {
    val colors = MinimapColors(
        line = DdiaryTheme.dataColors.dataGlucose,
        insulin = DdiaryTheme.dataColors.dataInsulin,
        meal = DdiaryTheme.dataColors.dataMeal,
        frame = MaterialTheme.colorScheme.onSurface,
        dayLine = MaterialTheme.colorScheme.outlineVariant.copy(alpha = MINIMAP_MIDNIGHT_ALPHA),
    )
    val label = stringResource(R.string.chart_minimap)
    val labelStyle = DdiaryTypography.from(MaterialTheme.typography).meta.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val textMeasurer = rememberTextMeasurer()
    val minGrabPx = with(LocalDensity.current) { DdiaryDimensions.minTouchTarget.toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val gestures = rememberMinimapGestureModifier(state, size, minGrabPx, onTap, onPan)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .onSizeChanged { size = it }
            .semantics { contentDescription = label }
            .then(gestures),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawMinimap(state, lineStyle, colors, labelStyle, textMeasurer)
        }
    }
}

@Composable
private fun rememberMinimapGestureModifier(
    state: ChartMinimapState,
    size: IntSize,
    minGrabPx: Float,
    onTap: (Long) -> Unit,
    onPan: ((Long) -> Unit)?,
): Modifier {
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnPan by rememberUpdatedState(onPan)
    val currentState by rememberUpdatedState(state)
    val currentSize by rememberUpdatedState(size)
    val currentMinGrabPx by rememberUpdatedState(minGrabPx)
    return Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val gestureState = currentState
            val width = currentSize.width.toFloat()
            val range = ChartLoadedRange(gestureState.loadedFromUtcMs, gestureState.loadedToUtcMs)
            val onFrame = chartMinimapFrameHit(
                pointerX = down.position.x,
                widthPx = width,
                viewport = gestureState.viewport,
                loadedRange = range,
                minGrabWidthPx = currentMinGrabPx,
            )
            val touchSlop = viewConfiguration.touchSlop
            var dragging = false
            var active = true
            while (active) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    active = false
                } else if (!change.pressed) {
                    if (!dragging && width > ZERO) {
                        currentOnTap(chartMinimapUtcMs(down.position.x / width, range.fromUtcMs, range.toUtcMs))
                    }
                    active = false
                } else {
                    val move = minimapMove(change.position - down.position, onFrame, touchSlop, dragging)
                    if (move == MinimapMove.DRAG) {
                        dragging = true
                        panMinimap(change, width, range, currentOnPan)
                    } else if (move == MinimapMove.IGNORE) {
                        active = false
                    }
                }
            }
        }
    }
}

private fun minimapMove(
    fromDown: Offset,
    onFrame: Boolean,
    touchSlop: Float,
    dragging: Boolean,
): MinimapMove = when {
    dragging -> MinimapMove.DRAG
    onFrame && abs(fromDown.x) > touchSlop && abs(fromDown.x) >= abs(fromDown.y) -> MinimapMove.DRAG
    abs(fromDown.x) > touchSlop || abs(fromDown.y) > touchSlop -> MinimapMove.IGNORE
    else -> MinimapMove.WAIT
}

private fun panMinimap(
    change: PointerInputChange,
    width: Float,
    range: ChartLoadedRange,
    onPan: ((Long) -> Unit)?,
) {
    val pan = change.position - change.previousPosition
    change.consume()
    val deltaMs = chartMinimapDragDeltaMs(pan.x, width, range.fromUtcMs, range.toUtcMs)
    if (deltaMs != 0L) onPan?.invoke(deltaMs)
}
