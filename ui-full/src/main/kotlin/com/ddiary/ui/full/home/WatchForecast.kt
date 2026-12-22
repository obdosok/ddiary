package com.ddiary.ui.full.home

/** What the forecast adds to the feed: the lines, the graph `end` (null keeps now) and the hint. */
data class WatchForecast(
    val lines: List<WatchGraphLine> = emptyList(),
    val endMs: Long? = null,
    val hint: WatchForecastHint? = null,
) {
    companion object {
        val NONE = WatchForecast()
    }
}
