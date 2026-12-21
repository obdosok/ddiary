package com.ddiary.platform.watch

/**
 * Level A extension slot filled by the `full` app (T11.35); the store app passes [EMPTY]. Values are
 * ready to serve: this module interprets no glucose value (spec 8.2). A non-null [graphLines] replaces
 * the single neutral line, target guides and forecast lines included.
 */
data class WatchExtension(
    val delta: String = "",
    val trend: String = "NONE",
    val isHigh: Boolean = false,
    val isLow: Boolean = false,
    val tir: String = "",
    val tirLow: String = "",
    val tirHigh: String = "",
    val graphLines: List<WatchLine>? = null,
    /** Level B: a low glucose alert is posted and not yet cleared or acknowledged. */
    val hypoAlert: Boolean = false,
    /** Level F: insulin on board ("1.2u"); null omits `predictIOB`. */
    val predictIob: String? = null,
    /** Level F: the neutral forecast hint; null omits `predictBWP`. */
    val predictBwp: String? = null,
    /** Level F: the graph's `end` when the forecast lines reach past now; null keeps now. */
    val graphEnd: Long? = null,
) {
    companion object {
        val EMPTY = WatchExtension()
    }
}
