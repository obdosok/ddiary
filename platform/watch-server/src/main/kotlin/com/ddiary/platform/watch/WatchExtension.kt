package com.ddiary.platform.watch

/** One drawn graph point: UTC epoch ms and a value already in the display unit. */
data class WatchPoint(val utcEpochMs: Long, val value: Double)

/** A named, coloured graph line (`color` like "0xBBBBBB") or target guide of the watch face. */
data class WatchLine(val name: String, val color: String, val points: List<WatchPoint>)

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
