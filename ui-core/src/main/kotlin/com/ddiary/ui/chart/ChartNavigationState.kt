package com.ddiary.ui.chart

/** Navigation-specific chart state; loaded range drives the minimap (UI spec 0006). */
data class ChartNavigationState(
    val loadedRange: ChartLoadedRange? = null,
    val customRange: Boolean = false,
    val datePickerVisible: Boolean = false,
    val fullscreen: Boolean = false,
)
