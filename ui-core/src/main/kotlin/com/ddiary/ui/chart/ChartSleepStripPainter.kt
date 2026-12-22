package com.ddiary.ui.chart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

private const val EDGE_INSET_DP = 2
private const val BACKDROP_ALPHA = 0.18f
private const val ZERO = 0f

/** The strip's colour and state for one paint pass. */
internal data class ChartSleepVisual(val state: ChartSleepStripState, val color: Color)

/**
 * Draws the 24 dp sleep strip in plot space (UI spec 0018 "Sleep strip"): a session without stages
 * is one flat bar; a session with stages is a faint bar of its extent with each stage on its row,
 * awake at the top and deep at the bottom. No labels are drawn; the stage names are accessibility text.
 */
internal class ChartSleepStripPainter(
    private val visual: ChartSleepVisual,
    private val plotWidth: Float,
    private val stripTop: Float,
) {
    fun paint(scope: DrawScope) {
        with(scope) {
            val stripHeight = CHART_SLEEP_STRIP_HEIGHT_DP.dp.toPx()
            val inset = EDGE_INSET_DP.dp.toPx()
            val usable = stripHeight - 2 * inset
            clipRect(left = ZERO, top = stripTop, right = plotWidth, bottom = stripTop + stripHeight) {
                for (bar in visual.state.bars) drawBar(bar, stripTop + inset, usable)
            }
        }
    }

    private fun DrawScope.drawBar(bar: ChartSleepBar, top: Float, usable: Float) {
        val left = bar.startFraction * plotWidth
        val width = (bar.endFraction - bar.startFraction) * plotWidth
        if (bar.isFlat) {
            drawRect(color = visual.color, topLeft = Offset(left, top), size = Size(width, usable))
            return
        }
        drawRect(
            color = visual.color.copy(alpha = BACKDROP_ALPHA),
            topLeft = Offset(left, top),
            size = Size(width, usable),
        )
        val rowHeight = usable / ChartSleepLevel.entries.size
        for (segment in bar.segments) {
            drawRect(
                color = visual.color,
                topLeft = Offset(segment.startFraction * plotWidth, top + segment.level.ordinal * rowHeight),
                size = Size((segment.endFraction - segment.startFraction) * plotWidth, rowHeight),
            )
        }
    }
}
