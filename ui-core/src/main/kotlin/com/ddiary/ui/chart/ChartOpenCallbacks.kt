package com.ddiary.ui.chart

/**
 * Outbound open callbacks of the glucose chart and fullscreen chart (UI spec 0006): the Sources
 * action opens data sources, and a marker tap opens the record editor.
 */
data class ChartOpenCallbacks(
    val onOpenSources: (() -> Unit)? = null,
    val onOpenRecord: (ChartRecordRef) -> Unit = {},
    val activity: ChartActivityCallbacks = ChartActivityCallbacks(),
)
