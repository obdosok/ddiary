package com.ddiary.platform.widget

/**
 * Level A extension slot filled by the `full` app (T11.31); the store app passes [EMPTY]. Values are
 * ready to draw: this module interprets no glucose value (UI spec 0015 section 2). The colour,
 * arrow, delta, spoken suffix and forecast are shown only while the reading is fresh; [extraText] is the
 * insulin line under the footer.
 */
data class WidgetExtension(
    val rangeBandMgDl: Pair<Double, Double>? = null,
    val valueColorArgb: Int? = null,
    val valueColorNightArgb: Int? = null,
    val appArrowText: String? = null,
    val deltaText: String? = null,
    val spokenSuffix: String? = null,
    val extraText: String? = null,
    val forecast: WidgetForecast? = null,
) {
    companion object {
        val EMPTY = WidgetExtension()
    }
}
