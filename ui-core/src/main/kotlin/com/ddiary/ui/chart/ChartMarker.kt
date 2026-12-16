package com.ddiary.ui.chart

/** One laid-out chart event marker with its lane and optional label text (UI spec 0006). */
data class ChartMarker(
    val event: ChartEvent,
    val x: Float,
    val lane: ChartMarkerLane,
    val label: String?,
)
