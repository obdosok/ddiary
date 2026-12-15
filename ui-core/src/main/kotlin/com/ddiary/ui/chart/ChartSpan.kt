package com.ddiary.ui.chart

/** Range-chip spans of the glucose chart, in milliseconds (UI spec 0006; docs/specs/0006-ui-core.md). */
enum class ChartSpan(val millis: Long) {
    THREE_HOURS(10_800_000L),
    SIX_HOURS(21_600_000L),
    TWENTY_FOUR_HOURS(86_400_000L),
    THREE_DAYS(259_200_000L),
}
