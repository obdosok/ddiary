package com.ddiary.ui.extension

import androidx.compose.ui.graphics.drawscope.DrawScope
import com.ddiary.ui.chart.ChartGeometry
import com.ddiary.ui.chart.ChartViewport

/** Level B/F background layer drawn behind the chart line (docs/specs/0006-ui-core.md). */
fun interface ChartBackgroundLayer {
    fun draw(scope: DrawScope, viewport: ChartViewport, geometry: ChartGeometry)
}
