package com.ddiary.ui.chart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.ui.extension.ChartLineStyle
import com.ddiary.ui.extension.ChartSlots

private const val LINE_WIDTH_DP = 2
private const val GRID_WIDTH_DP = 1
private const val DOT_RADIUS_DP = 3
private const val DIAMOND_RADIUS_DP = 5
private const val DIAMOND_STROKE_DP = 1.5f
private const val LABEL_GAP_DP = 2
private const val EDGE_LABEL_INSET_DP = 2
private const val ZERO = 0f

internal data class ChartCanvasPalette(
    val lineColor: Color,
    val fingerstickColor: Color,
    val insulinColor: Color,
    val mealColor: Color,
    val gridColor: Color,
    val surfaceColor: Color,
    val neutralColor: Color,
    val neutralContainerColor: Color,
)

internal data class ManualPointMark(
    val fillColor: Color,
    val strokeColor: Color,
)

internal fun manualPointMark(
    status: GlucosePlausibilityStatus,
    palette: ChartCanvasPalette,
): ManualPointMark = if (status == GlucosePlausibilityStatus.OUT_OF_RANGE) {
    ManualPointMark(fillColor = palette.neutralContainerColor, strokeColor = palette.neutralColor)
} else {
    ManualPointMark(fillColor = palette.surfaceColor, strokeColor = palette.fingerstickColor)
}

internal data class ChartCanvasLabels(
    val lo: String,
    val hi: String,
    val style: TextStyle,
    val textMeasurer: TextMeasurer,
)

internal fun chartLineWidth(baseWidthPx: Float, style: ChartLineStyle): Float =
    baseWidthPx * style.widthScale

internal data class ChartCanvasVisuals(
    val palette: ChartCanvasPalette,
    val labels: ChartCanvasLabels,
    val markers: List<ChartMarker>,
    val activity: ChartActivityVisual? = null,
    val sleep: ChartSleepVisual? = null,
    val dayLabel: String? = null,
)

/** Draws the chart layers: background slot, grid, strands, dots, manual diamonds, events, axes, LO/HI. */
internal class ChartCanvasPainter(
    private val geometry: ChartGeometry,
    private val gutters: ChartGutters,
    private val content: ChartCanvasState,
    private val slots: ChartSlots,
    private val visuals: ChartCanvasVisuals,
) {
    private val palette = visuals.palette
    private val labels = visuals.labels
    private val markers = visuals.markers

    fun paint(scope: DrawScope) {
        scope.withTransform({ translate(gutters.left, gutters.top) }) {
            clipRect(left = ZERO, top = ZERO, right = geometry.size.width, bottom = geometry.size.height) {
                slots.forecast?.layer?.draw(this, content.viewport, geometry)
                drawBackground()
                drawGrid()
                drawHourLines()
                drawMidnightLines()
                drawStrands()
                drawDots()
                drawManualPoints()
                ChartMarkerPainter(markers, geometry, palette, labels).paint(this)
            }
            visuals.activity?.let { band ->
                ChartActivityBandPainter(band, geometry.size.width, geometry.size.height, labels).paint(this)
            }
            visuals.sleep?.let { strip ->
                ChartSleepStripPainter(strip, geometry.size.width, geometry.size.height + gutters.band).paint(this)
            }
            drawDayLabel()
            drawEdgeLabels()
            drawYLabels()
            drawXLabels()
        }
    }

    private fun DrawScope.drawBackground() {
        slots.background?.draw(this, content.viewport, geometry)
    }

    private fun DrawScope.drawGrid() {
        val stroke = GRID_WIDTH_DP.dp.toPx()
        for (tick in geometry.axes.yTicks) {
            drawLine(
                color = palette.gridColor,
                start = Offset(ZERO, tick.y),
                end = Offset(geometry.size.width, tick.y),
                strokeWidth = stroke,
            )
        }
    }

    private fun DrawScope.drawHourLines() {
        val stroke = GRID_WIDTH_DP.dp.toPx()
        val color = chartHourLineColor(palette.gridColor)
        for (tick in geometry.axes.xTicks) {
            drawLine(
                color = color,
                start = Offset(tick.x, ZERO),
                end = Offset(tick.x, geometry.size.height),
                strokeWidth = stroke,
            )
        }
    }

    private fun DrawScope.drawMidnightLines() {
        val stroke = GRID_WIDTH_DP.dp.toPx()
        val color = chartMidnightLineColor(palette.gridColor)
        for (x in geometry.axes.midnightLinesX) {
            drawLine(
                color = color,
                start = Offset(x, ZERO),
                end = Offset(x, geometry.size.height),
                strokeWidth = stroke,
            )
        }
    }

    private fun DrawScope.drawStrands() {
        val lineWidth = LINE_WIDTH_DP.dp.toPx()
        val styler = slots.lineStyle
        for (strand in geometry.strands) {
            if (strand.size < 2) continue
            if (styler == null) {
                val path = Path()
                val first = strand.first()
                path.moveTo(geometry.xFor(first.utcMs), geometry.yFor(first.value.mgDl))
                for (index in 1 until strand.size) {
                    val point = strand[index]
                    path.lineTo(geometry.xFor(point.utcMs), geometry.yFor(point.value.mgDl))
                }
                drawPath(
                    path = path,
                    color = palette.lineColor,
                    style = Stroke(width = lineWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            } else {
                for (index in 1 until strand.size) {
                    val start = strand[index - 1]
                    val end = strand[index]
                    val style = styler.invoke(end)
                    drawLine(
                        color = style.color,
                        start = Offset(geometry.xFor(start.utcMs), geometry.yFor(start.value.mgDl)),
                        end = Offset(geometry.xFor(end.utcMs), geometry.yFor(end.value.mgDl)),
                        strokeWidth = chartLineWidth(lineWidth, style),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }

    private fun DrawScope.drawDots() {
        if (!geometry.showDots) return
        val radius = DOT_RADIUS_DP.dp.toPx()
        val styler = slots.lineStyle
        for (strand in geometry.strands) {
            for (point in strand) {
                val color = styler?.invoke(point)?.color ?: palette.lineColor
                drawCircle(
                    color = color,
                    radius = radius,
                    center = Offset(geometry.xFor(point.utcMs), geometry.yFor(point.value.mgDl)),
                )
            }
        }
    }

    private fun DrawScope.drawManualPoints() {
        val radius = DIAMOND_RADIUS_DP.dp.toPx()
        val stroke = DIAMOND_STROKE_DP.dp.toPx()
        for (point in geometry.manualPoints) {
            val x = geometry.xFor(point.utcMs)
            val y = geometry.yFor(point.value.mgDl)
            val path = Path().apply {
                moveTo(x, y - radius)
                lineTo(x + radius, y)
                lineTo(x, y + radius)
                lineTo(x - radius, y)
                close()
            }
            val mark = manualPointMark(point.status, palette)
            drawPath(path, color = mark.fillColor)
            drawPath(path, color = mark.strokeColor, style = Stroke(width = stroke))
        }
    }

    private fun DrawScope.drawDayLabel() {
        val text = visuals.dayLabel ?: return
        val layout = labels.textMeasurer.measure(text = text, style = labels.style)
        val top = (-gutters.top + (gutters.top - layout.size.height) / 2f).coerceAtLeast(-gutters.top)
        drawText(layout, topLeft = Offset(ZERO, top))
    }

    private fun DrawScope.drawEdgeLabels() {
        val inset = EDGE_LABEL_INSET_DP.dp.toPx()
        for (marker in geometry.edgeMarkers) {
            val text = if (marker.edge == ChartGeometry.Edge.BOTTOM) labels.lo else labels.hi
            val layout = labels.textMeasurer.measure(text = text, style = labels.style)
            val width = layout.size.width.toFloat()
            val height = layout.size.height.toFloat()
            val maxX = (geometry.size.width - width).coerceAtLeast(ZERO)
            val x = (marker.x - width / 2f).coerceIn(ZERO, maxX)
            val y = if (marker.edge == ChartGeometry.Edge.BOTTOM) {
                geometry.size.height - height - inset
            } else {
                inset
            }
            drawText(layout, topLeft = Offset(x, y))
        }
    }

    private fun DrawScope.drawYLabels() {
        val gap = LABEL_GAP_DP.dp.toPx()
        val rightEdge = -gap
        var lastBottom = Float.NEGATIVE_INFINITY
        for (tick in thinYTickLabels(geometry.axes.yTicks, this).sortedBy { it.y }) {
            val layout = labels.textMeasurer.measure(text = tick.label, style = labels.style)
            val height = layout.size.height.toFloat()
            val top = tick.y - height / 2f
            if (top >= lastBottom + gap) {
                val left = rightEdge - layout.size.width
                drawText(layout, topLeft = Offset(left, top))
                lastBottom = top + height
            }
        }
    }

    private fun DrawScope.drawXLabels() {
        val gap = LABEL_GAP_DP.dp.toPx()
        val layouts = geometry.axes.xTicks.associateWith { labels.textMeasurer.measure(text = it.label, style = labels.style) }
        val shown = thinXTickLabels(
            ticks = geometry.axes.xTicks,
            widthOf = { layouts.getValue(it).size.width.toFloat() },
            plotWidth = geometry.size.width,
            gapPx = gap,
        )
        for (tick in shown) {
            val layout = layouts.getValue(tick)
            val left = tick.x - layout.size.width / 2f
            drawText(layout, topLeft = Offset(left, geometry.size.height + gutters.band + gutters.sleep + gap))
        }
    }
}
