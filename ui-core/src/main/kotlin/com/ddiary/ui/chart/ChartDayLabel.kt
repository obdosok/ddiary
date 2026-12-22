package com.ddiary.ui.chart

import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DAY_LABEL_PATTERN = "EEE d MMMM"

/**
 * The date of the visible window, or both dates when local midnight is inside it, in the record
 * time zone of the X axis; `null` at the live end (UI spec 0006, T10.82).
 */
internal fun chartDayLabel(
    viewport: ChartViewport,
    offsetSecondsAt: (Long) -> Int,
    locale: Locale,
    rangeTemplate: String,
    away: Boolean,
): String? {
    if (!away) return null
    val formatter = DateTimeFormatter.ofPattern(DAY_LABEL_PATTERN, locale)
    val first = chartLocalDateAt(viewport.startUtcMs, offsetSecondsAt)
    val last = chartLocalDateAt(viewport.endUtcMs - 1L, offsetSecondsAt)
    return if (first == last) {
        first.format(formatter)
    } else {
        formatTemplate(locale, rangeTemplate, first.format(formatter), last.format(formatter))
    }
}
