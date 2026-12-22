package com.ddiary.ui.chart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp

private const val LINE_WIDTH_DP = 1.5f
private const val POINT_RADIUS_DP = 1.5f
private const val EDGE_INSET_DP = 2
private const val SPAN_ALPHA = 0.18f
private const val STRIP_RESERVE_DP = 8
private const val ZERO = 0f

/** The band's colour, state and localized labels for one paint pass. */
internal data class ChartActivityVisual(
    val state: ChartActivityBandState,
    val color: Color,
    val labels: ChartActivityLabels,
)

/**
 * Draws the 40 dp activity strip under the plot in plot space (UI spec 0018 "Activity band"):
 * session spans behind, the heart rate or steps line, the steps strip along the bottom when the
 * state has one, the scale label top-left, and the type name at each span's start. The line and the
 * type names stay above the strip's 8 dp; the line is clipped to the band and its values are
 * already clamped by the state.
 */
internal class ChartActivityBandPainter(
    private val visual: ChartActivityVisual,
    private val plotWidth: Float,
    private val bandTop: Float,
    private val chartLabels: ChartCanvasLabels,
) {
    fun paint(scope: DrawScope) {
        with(scope) {
            val bandHeight = CHART_ACTIVITY_BAND_HEIGHT_DP.dp.toPx()
            clipRect(left = ZERO, top = bandTop, right = plotWidth, bottom = bandTop + bandHeight) {
                drawSpans(bandHeight)
                drawLines(bandHeight)
                drawStepsStrip(bandHeight)
                drawScaleLabel(bandHeight)
            }
        }
    }

    private fun DrawScope.bottomReserve(): Float =
        if (visual.state.stepsStrip.isEmpty()) EDGE_INSET_DP.dp.toPx() else STRIP_RESERVE_DP.dp.toPx()

    private fun DrawScope.drawStepsStrip(bandHeight: Float) {
        val bottom = bandTop + bandHeight
        for (bin in visual.state.stepsStrip) {
            val left = bin.startFraction * plotWidth
            drawRect(
                color = visual.color.copy(alpha = bin.level.alpha),
                topLeft = Offset(left, bottom - bin.level.thicknessDp.dp.toPx()),
                size = Size((bin.endFraction - bin.startFraction) * plotWidth, bin.level.thicknessDp.dp.toPx()),
            )
        }
    }

    private fun DrawScope.drawSpans(bandHeight: Float) {
        val inset = EDGE_INSET_DP.dp.toPx()
        val nameBottom = bandHeight - bottomReserve()
        for (span in visual.state.spans) {
            val left = span.startFraction * plotWidth
            val width = (span.endFraction - span.startFraction) * plotWidth
            drawRect(
                color = visual.color.copy(alpha = SPAN_ALPHA),
                topLeft = Offset(left, bandTop),
                size = Size(width, bandHeight),
            )
            val layout = chartLabels.textMeasurer.measure(
                text = visual.labels.types.getValue(span.session.type),
                style = chartLabels.style,
            )
            if (layout.size.height + inset > nameBottom) continue
            clipRect(left = left, top = bandTop, right = left + width, bottom = bandTop + bandHeight) {
                drawText(layout, topLeft = Offset(left + inset, bandTop + nameBottom - layout.size.height))
            }
        }
    }

    private fun DrawScope.drawLines(bandHeight: Float) {
        val inset = EDGE_INSET_DP.dp.toPx()
        val usable = bandHeight - inset - bottomReserve()
        val radius = POINT_RADIUS_DP.dp.toPx()
        val stroke = Stroke(width = LINE_WIDTH_DP.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        for (strand in visual.state.strands) {
            val offsets = strand.map { point ->
                Offset(point.xFraction * plotWidth, bandTop + inset + (1f - point.yFraction) * usable)
            }
            if (offsets.size == 1) {
                drawCircle(color = visual.color, radius = radius, center = offsets.single())
                continue
            }
            val path = Path().apply {
                moveTo(offsets.first().x, offsets.first().y)
                offsets.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path = path, color = visual.color, style = stroke)
        }
    }

    private fun DrawScope.drawScaleLabel(bandHeight: Float) {
        val inset = EDGE_INSET_DP.dp.toPx()
        val layout = chartLabels.textMeasurer.measure(
            text = visual.labels.scaleLabel(visual.state.scale),
            style = chartLabels.style,
        )
        if (layout.size.height + 2 * inset > bandHeight || layout.size.width > plotWidth) return
        drawText(layout, topLeft = Offset(inset, bandTop + inset))
    }
}
