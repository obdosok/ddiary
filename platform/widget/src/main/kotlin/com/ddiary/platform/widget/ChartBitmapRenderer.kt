package com.ddiary.platform.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path

private const val STROKE_DIVISOR = 28f
private const val MARKER_RADIUS_FACTOR = 1.5f
private const val MARKER_INSET_FACTOR = 2f
private const val NOW_LINE_STROKE_FACTOR = 0.5f
private const val DASH_ON_FACTOR = 3f
private const val DASH_OFF_FACTOR = 2f

/** Glance cannot draw on a canvas, so the line is drawn here and shown as an image. */
internal fun renderChartBitmap(chart: WidgetChart, widthPx: Int, heightPx: Int, colors: ChartColors): Bitmap {
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val stroke = heightPx / STROKE_DIVISOR
    chart.rangeBand?.let { (top, bottom) ->
        canvas.drawRect(0f, top, widthPx.toFloat(), bottom, fill(colors.band))
    }
    chart.forecast?.let { drawForecastBand(canvas, it, colors, stroke, heightPx) }
    drawStrands(canvas, chart.strands, colors.line, stroke)
    val dotPaint = fill(colors.line)
    chart.manualDots.forEach { canvas.drawCircle(it.x, it.y, stroke * MARKER_RADIUS_FACTOR, dotPaint) }
    canvas.drawEdgeMarkers(chart.edgeMarkers, fill(colors.marker), stroke, widthPx, heightPx)
    chart.forecast?.let { drawForecastLine(canvas, it, colors.forecastLine, stroke) }
    return bitmap
}

/** The soft band and the thin "now" line go under the readings, so the readings stay the strongest mark. */
private fun drawForecastBand(
    canvas: Canvas,
    forecast: ForecastGeometry,
    colors: ChartColors,
    stroke: Float,
    heightPx: Int,
) {
    if (forecast.band.size > 2) canvas.drawPath(pathOf(forecast.band).apply { close() }, fill(colors.forecastBand))
    val nowPaint = Paint().apply {
        color = colors.nowLine
        style = Paint.Style.STROKE
        strokeWidth = stroke * NOW_LINE_STROKE_FACTOR
    }
    canvas.drawLine(forecast.nowX, 0f, forecast.nowX, heightPx.toFloat(), nowPaint)
}

private fun drawForecastLine(canvas: Canvas, forecast: ForecastGeometry, color: Int, stroke: Float) {
    if (forecast.line.size < 2) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(stroke * DASH_ON_FACTOR, stroke * DASH_OFF_FACTOR), 0f)
    }
    canvas.drawPath(pathOf(forecast.line), paint)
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
