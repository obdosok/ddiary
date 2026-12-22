package com.ddiary.ui.chart

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToLong

private const val ONE_ZOOM = 1f
private const val ZERO_OFFSET = 0f
private const val SINGLE_POINTER = 1
private const val TWO_POINTERS = 2

/** Long-press drag callbacks of the chart readout; pan and zoom are suppressed while active. */
internal data class ChartReadoutGestures(
    val onStart: (Offset) -> Unit,
    val onMove: (Offset) -> Unit,
    val onEnd: () -> Unit,
)

private enum class GestureDecision { CANCELLED, TAP, PAN, PINCH, LONG_PRESS }

private data class GestureDecisionResult(
    val decision: GestureDecision,
    val event: PointerEvent?,
    val position: Offset,
    val upUptimeMs: Long,
)

/**
 * Optional tap and long-press readout gestures sharing the chart pointer pipeline. [onTap] acts at
 * once and returns whether the tap hit a marker or band; only a tap that hit nothing can start a
 * double tap.
 */
internal data class ChartTapGestures(
    val readout: ChartReadoutGestures? = null,
    val onTap: ((Offset) -> Boolean)? = null,
) {
    val hasHandlers: Boolean
        get() = readout != null || onTap != null
}

private data class ChartGestureTarget(
    val viewport: ChartViewport,
    val gutters: ChartGutters,
    val size: IntSize,
    val callbacks: ChartNavigationCallbacks,
)

private fun ChartNavigationCallbacks.hasHandlers(): Boolean = listOf(
    onPan != null,
    onZoom != null,
).any { it }

/**
 * One chart gesture pipeline (UI spec 0006): a long press starts the readout drag, a one-finger
 * drag past touch slop pans, two fingers pinch zoom, and a release without movement is a tap. The
 * long-press readout consumes its drag until release, so a pan never starts while the readout is
 * active.
 */
@Composable
internal fun rememberChartPanZoomModifier(
    viewport: ChartViewport,
    gutters: ChartGutters,
    size: IntSize,
    callbacks: ChartNavigationCallbacks,
    gestures: ChartTapGestures = ChartTapGestures(),
): Modifier {
    val latestViewport by rememberUpdatedState(viewport)
    val latestGutters by rememberUpdatedState(gutters)
    val latestSize by rememberUpdatedState(size)
    val latestCallbacks by rememberUpdatedState(callbacks)
    val latestGestures by rememberUpdatedState(gestures)
    if (!callbacks.hasHandlers() && !gestures.hasHandlers) return Modifier
    return Modifier.pointerInput(Unit) {
        val target = {
            ChartGestureTarget(
                viewport = latestViewport,
                gutters = latestGutters,
                size = latestSize,
                callbacks = latestCallbacks,
            )
        }
        var pendingTap: ChartTapRecord? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val result = awaitGestureDecision(down)
            pendingTap = if (result.decision == GestureDecision.TAP) {
                finishTap(down, result, pendingTap, latestGestures.onTap, target())
            } else {
                null
            }
            when (result.decision) {
                GestureDecision.CANCELLED, GestureDecision.TAP -> Unit
                GestureDecision.PAN -> awaitPan(down.id, result.event, target)
                GestureDecision.PINCH -> awaitPinch(target)
                GestureDecision.LONG_PRESS -> latestGestures.readout?.let { readout ->
                    awaitLongPressReadout(down.id, result.position, readout)
                }
            }
        }
    }
}

/** Acts on a tap at once, zooms when it is the second of a double tap, and returns the tap to remember, if any. */
private fun AwaitPointerEventScope.finishTap(
    down: PointerInputChange,
    result: GestureDecisionResult,
    pending: ChartTapRecord?,
    onTap: ((Offset) -> Boolean)?,
    target: ChartGestureTarget,
): ChartTapRecord? {
    val hit = onTap?.invoke(result.position) ?: false
    val doubleTap = !hit && isChartDoubleTap(
        previous = pending,
        downUptimeMs = down.uptimeMillis,
        position = result.position,
        timeoutMs = viewConfiguration.doubleTapTimeoutMillis,
        slopPx = CHART_DOUBLE_TAP_SLOP_DP.dp.toPx(),
    )
    if (doubleTap) emitZoom(CHART_DOUBLE_TAP_ZOOM, result.position, target)
    return if (hit || doubleTap) null else ChartTapRecord(result.upUptimeMs, result.position)
}

private suspend fun AwaitPointerEventScope.awaitGestureDecision(
    down: PointerInputChange,
): GestureDecisionResult {
    val touchSlop = viewConfiguration.touchSlop
    var decision: GestureDecision? = null
    var event: PointerEvent? = null
    var position = down.position
    var upUptimeMs = down.uptimeMillis
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (decision == null) {
            val current = awaitPointerEvent()
            event = current
            val pressed = current.changes.filter { it.pressed }
            val primary = current.changes.firstOrNull { it.id == down.id }
            if (primary != null) {
                position = primary.position
                upUptimeMs = primary.uptimeMillis
            }
            decision = classifyGestureDecision(
                downPosition = down.position,
                primary = primary,
                pressedCount = pressed.size,
                touchSlop = touchSlop,
            )
        }
    }
    return GestureDecisionResult(
        decision = decision ?: GestureDecision.LONG_PRESS,
        event = event,
        position = position,
        upUptimeMs = upUptimeMs,
    )
}

private fun classifyGestureDecision(
    downPosition: Offset,
    primary: PointerInputChange?,
    pressedCount: Int,
    touchSlop: Float,
): GestureDecision? = when {
    primary == null -> GestureDecision.CANCELLED
    pressedCount == 0 || !primary.pressed -> GestureDecision.TAP
    pressedCount >= TWO_POINTERS -> GestureDecision.PINCH
    (primary.position - downPosition).getDistance() > touchSlop -> GestureDecision.PAN
    else -> null
}

private suspend fun AwaitPointerEventScope.awaitPan(
    pointerId: PointerId,
    initialEvent: PointerEvent?,
    target: () -> ChartGestureTarget,
) {
    val initial = initialEvent?.changes?.firstOrNull { it.id == pointerId }
    if (initial != null && initial.pressed) {
        panBy(initial, target())
    }
    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        val change = event.changes.firstOrNull { it.id == pointerId }
        if (pressed.size != SINGLE_POINTER || change == null || !change.pressed) break
        panBy(change, target())
    }
}

private fun panBy(change: PointerInputChange, target: ChartGestureTarget) {
    val pan = change.position - change.previousPosition
    change.consume()
    val plotWidth = target.size.width - target.gutters.left - target.gutters.right
    if (pan.x == ZERO_OFFSET || plotWidth <= ZERO_OFFSET) return
    val deltaMs = (-(pan.x / plotWidth) * target.viewport.spanMillis).roundToLong()
    if (deltaMs != 0L) target.callbacks.onPan?.invoke(deltaMs)
}

private suspend fun AwaitPointerEventScope.awaitPinch(
    target: () -> ChartGestureTarget,
) {
    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        if (pressed.size < TWO_POINTERS) break
        val zoom = event.calculateZoom()
        val centroid = event.calculateCentroid(useCurrent = true)
        pressed.forEach { it.consume() }
        emitZoom(zoom, centroid, target())
    }
}

private fun emitZoom(zoom: Float, centroid: Offset, target: ChartGestureTarget) {
    val onZoom = target.callbacks.onZoom ?: return
    val plotWidth = target.size.width - target.gutters.left - target.gutters.right
    val validZoom = zoom != ONE_ZOOM && zoom > ZERO_OFFSET
    if (!validZoom || plotWidth <= ZERO_OFFSET) return
    val plotX = (centroid.x - target.gutters.left).coerceIn(ZERO_OFFSET, plotWidth)
    val fraction = plotX / plotWidth
    val anchorUtcMs = target.viewport.startUtcMs + (fraction * target.viewport.spanMillis).roundToLong()
    onZoom(1.0 / zoom.toDouble(), anchorUtcMs)
}

private suspend fun AwaitPointerEventScope.awaitLongPressReadout(
    pointerId: PointerId,
    startPosition: Offset,
    readout: ChartReadoutGestures,
) {
    readout.onStart(startPosition)
    try {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == pointerId }
            if (change == null || !change.pressed) break
            change.consume()
            readout.onMove(change.position)
        }
    } finally {
        readout.onEnd()
    }
}
