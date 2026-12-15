package com.ddiary.ui.chart

/**
 * Navigation callbacks of the glucose chart (UI spec 0006): pan and pinch zoom gestures on the
 * canvas, plus the TalkBack "Earlier" and "Later" actions that move the window by one span.
 */
data class ChartNavigationCallbacks(
    val onPan: ((deltaMs: Long) -> Unit)? = null,
    val onZoom: ((factor: Double, anchorUtcMs: Long) -> Unit)? = null,
    val onEarlier: (() -> Unit)? = null,
    val onLater: (() -> Unit)? = null,
)
