package com.ddiary.ui.full.forecast

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ddiary.ui.chart.ChartGeometry
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.extension.ChartBackgroundLayer
import kotlin.math.abs

private const val LINE_WIDTH_DP = 1.5f
private const val HATCH_WIDTH_DP = 1f
private const val HATCH_GAP_DP = 6
private const val HATCH_ALPHA = 0.35f
private const val LABEL_SP = 12
private const val LABEL_LIFT_DP = 8

/** Draws [layers] in order; the What-if curve goes over the faint live forecast. */
internal class ChartLayers(private val layers: List<ChartBackgroundLayer>) : ChartBackgroundLayer {
    override fun draw(scope: DrawScope, viewport: ChartViewport, geometry: ChartGeometry) {
        layers.forEach { it.draw(scope, viewport, geometry) }
    }
}

/**
 * The simulated curve of the What-if strip (UI spec 0016 section 2): a thin solid line and a hatched band in the one
 * forecast colour, with the fixed [label] word on the curve. Nothing about the curve depends on the value, so no
 * amount is marked, coloured or drawn as better than another.
 */
internal class WhatIfOverlayLayer(
    private val simulated: () -> ForecastUiState.Success?,
    private val color: Color,
    private val label: String,
) : ChartBackgroundLayer {
    override fun draw(scope: DrawScope, viewport: ChartViewport, geometry: ChartGeometry) {
        val points = simulated()?.points.orEmpty()
        val first = points.firstOrNull() ?: return
        if (abs(viewport.endUtcMs - first.timeMs) > ANCHOR_TOLERANCE_MS) return
        scope.clipRect(left = geometry.size.width, top = 0f, right = FAR_RIGHT_PX, bottom = geometry.size.height) {
            drawHatchedBand(points, geometry)
            drawCurve(points, geometry)
            drawLabel(points, geometry)
        }
    }

    private fun DrawScope.drawHatchedBand(points: List<ForecastUiPoint>, geometry: ChartGeometry) {
        if (points.size < 2) return
        val upper = points.map { Offset(geometry.xFor(it.timeMs), geometry.yFor(it.highMgDl)) }
        val lower = points.map { Offset(geometry.xFor(it.timeMs), geometry.yFor(it.lowMgDl)) }
        val band = Path().apply {
            moveTo(upper.first().x, upper.first().y)
            upper.drop(1).forEach { lineTo(it.x, it.y) }
            lower.asReversed().forEach { lineTo(it.x, it.y) }
            close()
        }
        val height = geometry.size.height
        val gap = HATCH_GAP_DP.dp.toPx()
        clipPath(band) {
            var x = upper.first().x - height
            while (x < upper.last().x) {
                drawLine(
                    color = color.copy(alpha = HATCH_ALPHA),
                    start = Offset(x, height),
                    end = Offset(x + height, 0f),
                    strokeWidth = HATCH_WIDTH_DP.dp.toPx(),
                )
                x += gap
            }
        }
    }

    private fun DrawScope.drawCurve(points: List<ForecastUiPoint>, geometry: ChartGeometry) {
        if (points.size < 2) return
        val path = Path().apply {
            moveTo(geometry.xFor(points.first().timeMs), geometry.yFor(points.first().mgDl))
            points.drop(1).forEach { lineTo(geometry.xFor(it.timeMs), geometry.yFor(it.mgDl)) }
        }
        drawPath(path, color = color, style = Stroke(width = LINE_WIDTH_DP.dp.toPx()))
    }

    private fun DrawScope.drawLabel(points: List<ForecastUiPoint>, geometry: ChartGeometry) {
        val anchor = points[points.size / 2]
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            this.color = this@WhatIfOverlayLayer.color.toArgb()
            textSize = LABEL_SP.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
        }
        val y = (geometry.yFor(anchor.mgDl) - LABEL_LIFT_DP.dp.toPx()).coerceAtLeast(paint.textSize)
        drawContext.canvas.nativeCanvas.drawText(label, geometry.xFor(anchor.timeMs), y, paint)
    }
}
