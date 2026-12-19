package com.ddiary.platform.widget

/** Marker clamped to the bottom (`LO`) or top (`HI`) edge, as on the chart (UI spec 0006). */
data class ChartEdgeMarker(val x: Float, val isLow: Boolean)
