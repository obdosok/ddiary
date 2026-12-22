package com.ddiary.ui.chart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp

private const val MARKER_RADIUS_DP = 5
private const val MARKER_STROKE_DP = 1.5f
private const val LABEL_TEXT_GAP_DP = 2
private const val LABEL_OUTLINE_DP = 3
private const val ZERO = 0f

/**
 * Draws event markers in their lanes with the data colours and shapes (UI spec 0006; design
 * system 2.2/7): filled down-triangle for bolus, outlined triangle for basal, filled circle for
 * meal, each with its short meta label when present; a label has an outline in the card colour so the
 * glucose line never runs through the text (T10.82). Markers and labels never rely on colour alone.
 */
internal class ChartMarkerPainter(
    private val markers: List<ChartMarker>,
    private val geometry: ChartGeometry,
    private val palette: ChartCanvasPalette,
    private val labels: ChartCanvasLabels,
) {
    fun paint(scope: DrawScope) {
        for (marker in markers) {
            val y = laneY(scope, marker.lane)
            drawShape(scope, marker, y)
            marker.label?.let { text -> drawLabel(scope, marker.x, y, marker.lane, text) }
        }
    }

    private fun laneY(scope: DrawScope, lane: ChartMarkerLane): Float = with(scope) {
        chartMarkerLaneCenterY(
            lane = lane,
            height = geometry.size.height,
            insetPx = CHART_MARKER_LANE_CENTER_DP.dp.toPx(),
        )
    }

    private fun drawShape(scope: DrawScope, marker: ChartMarker, y: Float) {
        with(scope) {
            val radius = MARKER_RADIUS_DP.dp.toPx()
            val top = y - radius
            val bottom = y + radius
            when (marker.event.kind) {
                ChartEventKind.BOLUS -> drawTriangle(marker.x, top, bottom, filled = true)
                ChartEventKind.BASAL -> drawTriangle(marker.x, top, bottom, filled = false)
                ChartEventKind.MEAL -> drawCircle(
                    color = palette.mealColor,
                    radius = radius,
                    center = Offset(marker.x, y),
                )
            }
        }
    }

    private fun DrawScope.drawTriangle(x: Float, top: Float, bottom: Float, filled: Boolean) {
        val path = Path().apply {
            val halfBase = MARKER_RADIUS_DP.dp.toPx()
            moveTo(x - halfBase, top)
            lineTo(x + halfBase, top)
            lineTo(x, bottom)
            close()
        }
        if (filled) {
            drawPath(path, color = palette.insulinColor)
        } else {
            drawPath(path, color = palette.surfaceColor)
            drawPath(path, color = palette.insulinColor, style = Stroke(width = MARKER_STROKE_DP.dp.toPx()))
        }
    }

    private fun drawLabel(
        scope: DrawScope,
        x: Float,
        markerY: Float,
        lane: ChartMarkerLane,
        text: String,
    ) {
        with(scope) {
            val layout = labels.textMeasurer.measure(text = text, style = labels.style)
            val width = layout.size.width.toFloat()
            val height = layout.size.height.toFloat()
            val radius = MARKER_RADIUS_DP.dp.toPx()
            val gap = LABEL_TEXT_GAP_DP.dp.toPx()
            val maxX = (geometry.size.width - width).coerceAtLeast(ZERO)
            val left = (x - width / 2f).coerceIn(ZERO, maxX)
            val rawTop = if (lane == ChartMarkerLane.TOP) {
                markerY + radius + gap
            } else {
                markerY - radius - gap - height
            }
            val maxY = (geometry.size.height - height).coerceAtLeast(ZERO)
            val top = rawTop.coerceIn(ZERO, maxY)
            drawChartOutlinedLabel(layout, Offset(left, top), palette.surfaceColor)
        }
    }
}

/** Draws [layout] over an outline in [outline]; the text keeps its own weight. */
internal fun DrawScope.drawChartOutlinedLabel(layout: TextLayoutResult, topLeft: Offset, outline: Color) {
    drawText(
        layout,
        color = outline,
        topLeft = topLeft,
        drawStyle = Stroke(width = LABEL_OUTLINE_DP.dp.toPx(), join = StrokeJoin.Round),
    )
    drawText(layout, topLeft = topLeft, drawStyle = Fill)
}
