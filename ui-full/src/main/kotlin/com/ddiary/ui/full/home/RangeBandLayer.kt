package com.ddiary.ui.full.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import com.ddiary.insights.TargetRange
import com.ddiary.ui.chart.ChartGeometry
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.extension.ChartBackgroundLayer

private const val LABEL_INSET_DP = 2

/**
 * Chart background slot drawing the shaded target range band with its bound labels at the right
 * edge (UI spec 0014 section 2; design system 2.3). The band carries no semantics.
 */
class RangeBandLayer(
    private val range: TargetRange,
    private val colors: RangeColors,
    private val lowLabel: String,
    private val highLabel: String,
    private val textMeasurer: TextMeasurer,
    private val labelStyle: TextStyle,
) : ChartBackgroundLayer {
    override fun draw(scope: DrawScope, viewport: ChartViewport, geometry: ChartGeometry) {
        val rect = rangeBandRect(geometry, range)
        scope.drawRect(
            color = colors.targetBand,
            topLeft = Offset(rect.left, rect.top),
            size = Size(rect.width, rect.height),
        )
        val lowLayout = textMeasurer.measure(lowLabel, labelStyle)
        val highLayout = textMeasurer.measure(highLabel, labelStyle)
        scope.drawBoundLabel(highLayout, geometry.yFor(range.high.mgDl), geometry)
        scope.drawBoundLabel(lowLayout, geometry.yFor(range.low.mgDl), geometry)
    }

    private fun DrawScope.drawBoundLabel(layout: TextLayoutResult, y: Float, geometry: ChartGeometry) {
        val inset = LABEL_INSET_DP.dp.toPx()
        val width = layout.size.width.toFloat()
        val height = layout.size.height.toFloat()
        val maxTop = (geometry.size.height - height).coerceAtLeast(0f)
        val left = (geometry.size.width - width - inset).coerceAtLeast(0f)
        val top = (y - height / 2f).coerceIn(0f, maxTop)
        drawText(layout, topLeft = Offset(left, top))
    }
}

/** Pixel rectangle between the target range bounds across the full chart width. */
internal fun rangeBandRect(geometry: ChartGeometry, range: TargetRange): Rect = Rect(
    left = 0f,
    top = geometry.yFor(range.high.mgDl),
    right = geometry.size.width,
    bottom = geometry.yFor(range.low.mgDl),
)
