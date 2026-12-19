package com.ddiary.platform.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

private const val STROKE_DIVISOR = 28f
private const val MARKER_RADIUS_FACTOR = 1.5f
private const val MARKER_INSET_FACTOR = 2f

/** Glance cannot draw on a canvas, so the line is drawn here and shown as an image. */
internal fun renderChartBitmap(chart: WidgetChart, widthPx: Int, heightPx: Int, colors: ChartColors): Bitmap {
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val stroke = heightPx / STROKE_DIVISOR
    chart.rangeBand?.let { (top, bottom) ->
        canvas.drawRect(0f, top, widthPx.toFloat(), bottom, fill(colors.band))
    }
    drawStrands(canvas, chart.strands, colors.line, stroke)
    val dotPaint = fill(colors.line)
    chart.manualDots.forEach { canvas.drawCircle(it.x, it.y, stroke * MARKER_RADIUS_FACTOR, dotPaint) }
    canvas.drawEdgeMarkers(chart.edgeMarkers, fill(colors.marker), stroke, widthPx, heightPx)
    return bitmap
}

private fun drawStrands(canvas: Canvas, strands: List<List<ChartPx>>, color: Int, stroke: Float) {
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val dotPaint = fill(color)
    for (strand in strands) {
        if (strand.size == 1) {
            canvas.drawCircle(strand[0].x, strand[0].y, stroke, dotPaint)
        } else {
            canvas.drawPath(pathOf(strand), linePaint)
        }
    }
}

private fun pathOf(strand: List<ChartPx>): Path = Path().apply {
    moveTo(strand[0].x, strand[0].y)
    strand.drop(1).forEach { lineTo(it.x, it.y) }
}

private fun Canvas.drawEdgeMarkers(
    markers: List<ChartEdgeMarker>,
    paint: Paint,
    stroke: Float,
    widthPx: Int,
    heightPx: Int,
) {
    val inset = stroke * MARKER_INSET_FACTOR
    for (marker in markers) {
        val y = if (marker.isLow) heightPx - inset else inset
        drawCircle(marker.x.coerceIn(inset, widthPx - inset), y, stroke * MARKER_RADIUS_FACTOR, paint)
    }
}

private fun fill(argb: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = argb
    style = Paint.Style.FILL
}
