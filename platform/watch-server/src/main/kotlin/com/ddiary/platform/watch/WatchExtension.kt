package com.ddiary.platform.watch

/**
 * Level A extension slot filled by the `full` app (T11.35); the store app passes [EMPTY]. Values are
 * ready to serve: this module interprets no glucose value (spec 8.2). A non-null [graphLines] replaces
 * the single neutral line, target guides included.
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
) {
    companion object {
        val EMPTY = WatchExtension()
    }
}
