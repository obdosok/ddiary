package com.ddiary.ui.chart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import com.ddiary.ui.extension.ChartLineStyle

private const val MINIMAP_MIN_MG_DL = 40.0
private const val MINIMAP_MAX_MG_DL = 300.0
private const val MINIMAP_LINE_WIDTH_DP = 1.5f
private const val MINIMAP_DAY_LINE_WIDTH_DP = 1
private const val MINIMAP_FRAME_STROKE_DP = 2
private const val MINIMAP_FRAME_INSET_DP = 2
private const val MINIMAP_MARK_RADIUS_DP = 3
private const val MINIMAP_MARK_STROKE_DP = 1.5f
private const val MINIMAP_MARK_INSET_DP = 6
private const val MINIMAP_LABEL_GAP_DP = 2
private const val ZERO = 0f

internal data class MinimapColors(
    val line: Color,
    val insulin: Color,
    val meal: Color,
    val frame: Color,
    val dayLine: Color,
)

internal fun DrawScope.drawMinimap(
    state: ChartMinimapState,
    lineStyle: ((ChartPoint) -> ChartLineStyle)?,
    colors: MinimapColors,
    labelStyle: TextStyle,
    textMeasurer: TextMeasurer,
) {
    drawMinimapDayLines(state, colors.dayLine, labelStyle, textMeasurer)
    drawMinimapLine(state.points, state.loadedFromUtcMs, state.loadedToUtcMs, colors.line, lineStyle)
    drawMinimapMarks(state, colors.insulin, colors.meal)
    drawMinimapFrame(state, colors.frame)
}

private fun DrawScope.drawMinimapDayLines(
    state: ChartMinimapState,
    color: Color,
    labelStyle: TextStyle,
    textMeasurer: TextMeasurer,
) {
    val stroke = MINIMAP_DAY_LINE_WIDTH_DP.dp.toPx()
    val gap = MINIMAP_LABEL_GAP_DP.dp.toPx()
    val midnights = chartMinimapMidnights(
        loadedFromUtcMs = state.loadedFromUtcMs,
        loadedToUtcMs = state.loadedToUtcMs,
        offsetSecondsAt = state.offsetSecondsAt,
    )
    for (midnight in midnights) {
        val x = chartMinimapFraction(midnight, state.loadedFromUtcMs, state.loadedToUtcMs) * size.width
        drawLine(
            color = color,
            start = Offset(x, ZERO),
            end = Offset(x, size.height),
            strokeWidth = stroke,
        )
        val dayLabel = chartMinimapDateLabel(midnight, state.offsetSecondsAt, state.formatting.locale)
        val layout = textMeasurer.measure(text = dayLabel, style = labelStyle)
        val maxX = (size.width - layout.size.width).coerceAtLeast(ZERO)
        drawText(layout, topLeft = Offset((x + gap).coerceIn(ZERO, maxX), ZERO))
    }
}

private fun DrawScope.drawMinimapLine(
    points: List<ChartPoint>,
    loadedFromUtcMs: Long,
    loadedToUtcMs: Long,
    defaultColor: Color,
    lineStyle: ((ChartPoint) -> ChartLineStyle)?,
) {
    val baseWidth = MINIMAP_LINE_WIDTH_DP.dp.toPx()
    for (strand in chartLineStrands(points, loadedFromUtcMs, loadedToUtcMs)) {
        if (strand.size < 2) continue
        if (lineStyle == null) {
            val path = Path()
            strand.forEachIndexed { index, point ->
                val x = chartMinimapFraction(point.utcMs, loadedFromUtcMs, loadedToUtcMs) * size.width
                val y = minimapY(point.value.mgDl, size.height)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = defaultColor,
                style = Stroke(width = baseWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        } else {
            for (index in 1 until strand.size) {
                val start = strand[index - 1]
                val end = strand[index]
                val style = lineStyle.invoke(end)
                drawLine(
                    color = style.color,
                    start = Offset(
                        chartMinimapFraction(start.utcMs, loadedFromUtcMs, loadedToUtcMs) * size.width,
                        minimapY(start.value.mgDl, size.height),
                    ),
                    end = Offset(
                        chartMinimapFraction(end.utcMs, loadedFromUtcMs, loadedToUtcMs) * size.width,
                        minimapY(end.value.mgDl, size.height),
                    ),
                    strokeWidth = chartLineWidth(baseWidth, style),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun DrawScope.drawMinimapMarks(
    state: ChartMinimapState,
    insulinColor: Color,
    mealColor: Color,
) {
    val radius = MINIMAP_MARK_RADIUS_DP.dp.toPx()
    val inset = MINIMAP_MARK_INSET_DP.dp.toPx()
    val marks = chartMinimapMarks(state.events, state.loadedFromUtcMs, state.loadedToUtcMs)
    for (mark in marks) {
        val x = mark.xFraction * size.width
        when (mark.kind) {
            ChartEventKind.BOLUS -> drawMinimapTriangle(x, inset, radius, insulinColor, filled = true)
            ChartEventKind.BASAL -> drawMinimapTriangle(x, inset, radius, insulinColor, filled = false)
            ChartEventKind.MEAL -> drawCircle(
                color = mealColor,
                radius = radius,
                center = Offset(x, size.height - inset),
            )
        }
    }
}

private fun DrawScope.drawMinimapTriangle(
    x: Float,
    centerY: Float,
    radius: Float,
    color: Color,
    filled: Boolean,
) {
    val path = Path().apply {
        moveTo(x - radius, centerY - radius)
        lineTo(x + radius, centerY - radius)
        lineTo(x, centerY + radius)
        close()
    }
    if (filled) {
        drawPath(path, color = color)
    } else {
        drawPath(path, color = color, style = Stroke(width = MINIMAP_MARK_STROKE_DP.dp.toPx()))
    }
}

private fun DrawScope.drawMinimapFrame(state: ChartMinimapState, color: Color) {
    val stroke = MINIMAP_FRAME_STROKE_DP.dp.toPx()
    val inset = MINIMAP_FRAME_INSET_DP.dp.toPx()
    val startX = chartMinimapFraction(
        state.viewport.startUtcMs,
        state.loadedFromUtcMs,
        state.loadedToUtcMs,
    ) * size.width
    val endX = chartMinimapFraction(
        state.viewport.endUtcMs,
        state.loadedFromUtcMs,
        state.loadedToUtcMs,
    ) * size.width
    val frameWidth = (endX - startX).coerceAtLeast(stroke)
    drawRect(
        color = color,
        topLeft = Offset(startX, inset),
        size = Size(frameWidth, (size.height - 2 * inset).coerceAtLeast(stroke)),
        style = Stroke(width = stroke),
    )
}

private fun minimapY(mgDl: Double, height: Float): Float {
    val clamped = mgDl.coerceIn(MINIMAP_MIN_MG_DL, MINIMAP_MAX_MG_DL)
    val fraction = ((clamped - MINIMAP_MIN_MG_DL) / (MINIMAP_MAX_MG_DL - MINIMAP_MIN_MG_DL)).toFloat()
    return height - fraction * height
}
