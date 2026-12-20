package com.ddiary.ui.full.forecast

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.ddiary.ui.chart.ChartGeometry
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.extension.ChartBackgroundLayer

private const val MS_PER_MINUTE = 60_000L
private const val NOW_LINE_DP = 1
private const val NOW_LINE_ALPHA = 0.6f
private const val LINE_WIDTH_DP = 2
private const val DASH_DP = 8
private const val GAP_DP = 5
private const val DOT_GAP_DP = 6
private const val DOT_LENGTH_PX = 0.01f
private const val UNCERTAIN_ALPHA = 0.55f
private const val BAND_LAYER_ALPHA = 0.1f
private const val OUTER_FEATHER = 1f
private const val MIDDLE_FEATHER = 0.66f
private const val INNER_FEATHER = 0.33f
private val BAND_FEATHER_SCALES = listOf(OUTER_FEATHER, MIDDLE_FEATHER, INNER_FEATHER)

/** The confident and the low-confidence part of the line; the parts share the point at the cut. */
internal data class ForecastLinePieces(
    val confident: List<ForecastUiPoint>,
    val uncertain: List<ForecastUiPoint>,
)

internal fun forecastLinePieces(points: List<ForecastUiPoint>, lowConfidenceFromMinutes: Int?): ForecastLinePieces {
    val startMs = points.firstOrNull()?.timeMs ?: return ForecastLinePieces(emptyList(), emptyList())
    val cutMs = lowConfidenceFromMinutes?.let { startMs + it * MS_PER_MINUTE } ?: Long.MAX_VALUE
    return ForecastLinePieces(
        confident = points.filter { it.timeMs <= cutMs },
        uncertain = if (lowConfidenceFromMinutes == null) emptyList() else points.filter { it.timeMs >= cutMs },
    )
}

/**
 * Chart forecast layer (UI spec 0016 section 2): a dashed line from the current value, a soft feathered band
 * that fades out to the right, and a lighter dotted line from `lowConfidenceFromMinutes`, with a thin "now" line at
 * the first point. It is drawn at its true times on the chart's own time axis and clipped from the first point to the
 * plot's right edge, so it moves with a pan and never covers a recorded reading; it uses one colour everywhere: no
 * point is coloured by range and the band is not a risk range. Dashed and dotted styles carry the meaning, not colour.
 */
class ForecastOverlayLayer(
    private val state: ForecastUiState.Success,
    private val color: Color,
) : ChartBackgroundLayer {
    override fun draw(scope: DrawScope, viewport: ChartViewport, geometry: ChartGeometry) {
        val first = state.points.firstOrNull() ?: return
        scope.clipFromFirstPoint(first, geometry) {
            drawNowLine(geometry.xFor(first.timeMs), geometry)
            drawBand(geometry)
            val pieces = forecastLinePieces(state.points, state.lowConfidenceFromMinutes)
            drawLine(pieces.confident, geometry, dashed = true)
            drawLine(pieces.uncertain, geometry, dashed = false)
        }
    }

    private fun DrawScope.drawNowLine(x: Float, geometry: ChartGeometry) {
        drawLine(
            color = color.copy(alpha = NOW_LINE_ALPHA),
            start = Offset(x, 0f),
            end = Offset(x, geometry.size.height),
            strokeWidth = NOW_LINE_DP.dp.toPx(),
        )
    }

    private fun DrawScope.drawBand(geometry: ChartGeometry) {
        val points = state.points
        if (points.size < 2) return
        val fade = Brush.horizontalGradient(
            colors = listOf(color, color.copy(alpha = 0f)),
            startX = geometry.xFor(points.first().timeMs),
            endX = geometry.xFor(points.last().timeMs),
        )
        for (scale in BAND_FEATHER_SCALES) {
            val upper = points.map { it.edge(geometry, it.mgDl + (it.highMgDl - it.mgDl) * scale) }
            val lower = points.map { it.edge(geometry, it.mgDl - (it.mgDl - it.lowMgDl) * scale) }
            val path = Path().apply {
                moveTo(upper.first().x, upper.first().y)
                upper.drop(1).forEach { lineTo(it.x, it.y) }
                lower.asReversed().forEach { lineTo(it.x, it.y) }
                close()
            }
            drawPath(path, brush = fade, alpha = BAND_LAYER_ALPHA)
        }
    }

    private fun DrawScope.drawLine(points: List<ForecastUiPoint>, geometry: ChartGeometry, dashed: Boolean) {
        if (points.size < 2) return
        val width = LINE_WIDTH_DP.dp.toPx()
        val path = Path().apply {
            moveTo(geometry.xFor(points.first().timeMs), geometry.yFor(points.first().mgDl))
            points.drop(1).forEach { lineTo(geometry.xFor(it.timeMs), geometry.yFor(it.mgDl)) }
        }
        val style = if (dashed) {
            val dashes = floatArrayOf(DASH_DP.dp.toPx(), GAP_DP.dp.toPx())
            Stroke(width = width, pathEffect = PathEffect.dashPathEffect(dashes))
        } else {
            Stroke(
                width = width,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(DOT_LENGTH_PX, DOT_GAP_DP.dp.toPx())),
            )
        }
        drawPath(path, color = if (dashed) color else color.copy(alpha = UNCERTAIN_ALPHA), style = style)
    }
}

private fun ForecastUiPoint.edge(geometry: ChartGeometry, mgDl: Double) =
    Offset(geometry.xFor(timeMs), geometry.yFor(mgDl))

/** Clips [block] to the plot from the forecast's [first] point to the right edge (UI spec 0016 section 2). */
internal fun DrawScope.clipFromFirstPoint(
    first: ForecastUiPoint,
    geometry: ChartGeometry,
    block: DrawScope.() -> Unit,
) {
    val left = geometry.xFor(first.timeMs).coerceAtLeast(0f)
    if (left >= geometry.size.width) return
    clipRect(left = left, top = 0f, right = geometry.size.width, bottom = geometry.size.height, block = block)
}
