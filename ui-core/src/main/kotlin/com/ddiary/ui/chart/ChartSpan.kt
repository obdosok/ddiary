package com.ddiary.ui.chart

private const val MILLIS_PER_HOUR = 3_600_000L
private const val THREE_HOURS_MS = 3 * MILLIS_PER_HOUR
private const val SIX_HOURS_MS = 6 * MILLIS_PER_HOUR
private const val TWENTY_FOUR_HOURS_MS = 24 * MILLIS_PER_HOUR
private const val THREE_DAYS_MS = 72 * MILLIS_PER_HOUR

/** Range-chip spans of the glucose chart, in milliseconds (UI spec 0006; docs/specs/0006-ui-core.md). */
enum class ChartSpan(val millis: Long) {
    THREE_HOURS(THREE_HOURS_MS),
    SIX_HOURS(SIX_HOURS_MS),
    TWENTY_FOUR_HOURS(TWENTY_FOUR_HOURS_MS),
    THREE_DAYS(THREE_DAYS_MS),
    ;

    companion object {
        /** The chip matching an exact span, or `null` when the window was zoomed to another span. */
        fun matching(millis: Long): ChartSpan? = entries.firstOrNull { it.millis == millis }
    }
}
