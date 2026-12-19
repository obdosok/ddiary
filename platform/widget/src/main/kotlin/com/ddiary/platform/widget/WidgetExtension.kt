package com.ddiary.platform.widget

/**
 * Level A extension slot filled by the `full` app (T11.31); the store app passes [EMPTY]. Values are
 * ready to draw: this module interprets no glucose value (UI spec 0015 section 2).
 */
data class WidgetExtension(
    val rangeBandMgDl: Pair<Double, Double>? = null,
    val valueColorArgb: Int? = null,
    val extraText: String? = null,
) {
    companion object {
        val EMPTY = WidgetExtension()
    }
}
