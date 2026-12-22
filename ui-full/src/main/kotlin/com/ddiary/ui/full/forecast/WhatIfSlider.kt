package com.ddiary.ui.full.forecast

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal const val WHAT_IF_SLIDER_HEIGHT_DP = 48
private const val TRACK_HEIGHT_DP = 6f
private const val THUMB_RADIUS_DP = 9f
private const val DISABLED_ALPHA = 0.38f

/**
 * Where the track and the thumb sit on a slider [widthPx] wide (UI spec 0016): the track runs edge to edge, with no
 * inset, and the thumb centre travels over [thumbRadiusPx] to `widthPx - thumbRadiusPx` so the thumb stays inside.
 * Material's Slider keeps a fixed inset of about 10 dp per end that no thumb size removes, hence this drawing.
 */
internal data class WhatIfSliderGeometry(val widthPx: Float, val thumbRadiusPx: Float, val steps: Int) {
    val trackStartPx: Float get() = 0f
    val trackEndPx: Float get() = widthPx

    fun thumbCentreX(step: Int): Float {
        val travel = (widthPx - 2 * thumbRadiusPx).coerceAtLeast(0f)
        return thumbRadiusPx + travel * step.coerceIn(0, steps) / steps
    }

    /** The thumb centre: under the finger at [fingerX] while dragged, kept inside the track, else on [step]. */
    fun thumbCentreX(step: Int, fingerX: Float?): Float =
        fingerX?.coerceIn(thumbRadiusPx, (widthPx - thumbRadiusPx).coerceAtLeast(thumbRadiusPx)) ?: thumbCentreX(step)

    fun stepAt(x: Float): Int {
        val travel = (widthPx - 2 * thumbRadiusPx).coerceAtLeast(1f)
        return ((x - thumbRadiusPx) / travel * steps).roundToInt().coerceIn(0, steps)
    }
}

/** The spoken [description] of the slider and its [state] (the value, or the reason it is off). */
internal data class WhatIfSliderText(val description: String, val state: String)

/** The What-if slider: [steps] steps from 0, dragged or tapped anywhere on its full width, 48 dp high. */
@Composable
internal fun whatIfSlider(
    step: Int,
    enabled: Boolean,
    onStepChange: (Int) -> Unit,
    text: WhatIfSliderText,
    modifier: Modifier = Modifier,
) {
    val stepsEnd = WHAT_IF_STEPS.toFloat()
    var widthPx by remember { mutableIntStateOf(0) }
    var fingerX by remember { mutableStateOf<Float?>(null) }
    // A drag cut short by disabling gets no end callback, and the thumb must stand on the value.
    LaunchedEffect(enabled) { if (!enabled) fingerX = null }
    val colors = MaterialTheme.colorScheme
    val alpha = if (enabled) 1f else DISABLED_ALPHA
    val active = colors.primary.copy(alpha = alpha)
    val inactive = colors.surfaceVariant.copy(alpha = alpha)
    Box(
        modifier = modifier
            .height(WHAT_IF_SLIDER_HEIGHT_DP.dp)
            .onSizeChanged { widthPx = it.width }
            .pointerInput(enabled, widthPx) {
                if (!enabled) return@pointerInput
                val geometry = WhatIfSliderGeometry(widthPx.toFloat(), THUMB_RADIUS_DP.dp.toPx(), WHAT_IF_STEPS)
                detectTapGestures { onStepChange(geometry.stepAt(it.x)) }
            }
            .pointerInput(enabled, widthPx) {
                if (!enabled) return@pointerInput
                val geometry = WhatIfSliderGeometry(widthPx.toFloat(), THUMB_RADIUS_DP.dp.toPx(), WHAT_IF_STEPS)
                detectHorizontalDragGestures(
                    onDragStart = {
                        fingerX = it.x
                        onStepChange(geometry.stepAt(it.x))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        fingerX = change.position.x
                        onStepChange(geometry.stepAt(change.position.x))
                    },
                    onDragEnd = { fingerX = null },
                    onDragCancel = { fingerX = null },
                )
            }
            .semantics {
                contentDescription = text.description
                stateDescription = text.state
                progressBarRangeInfo = ProgressBarRangeInfo(step.toFloat(), 0f..stepsEnd, WHAT_IF_STEPS - 1)
                if (!enabled) disabled()
                setProgress { target ->
                    onStepChange(target.roundToInt().coerceIn(0, WHAT_IF_STEPS))
                    true
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val geometry = WhatIfSliderGeometry(size.width, THUMB_RADIUS_DP.dp.toPx(), WHAT_IF_STEPS)
            val trackHeight = TRACK_HEIGHT_DP.dp.toPx()
            val top = (size.height - trackHeight) / 2
            val corner = CornerRadius(trackHeight / 2)
            drawTrack(inactive, Rect(geometry.trackStartPx, top, geometry.trackEndPx, top + trackHeight), corner)
            val thumbX = geometry.thumbCentreX(step, fingerX)
            drawTrack(active, Rect(geometry.trackStartPx, top, thumbX, top + trackHeight), corner)
            drawCircle(active, THUMB_RADIUS_DP.dp.toPx(), Offset(thumbX, size.height / 2))
        }
    }
}

private fun DrawScope.drawTrack(color: Color, rect: Rect, corner: CornerRadius) {
    drawRoundRect(color, rect.topLeft, rect.size, corner)
}
