package com.ddiary.ui.chart

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import com.ddiary.ui.R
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

@Composable
internal fun chartDayLabelFor(content: ChartCanvasState): String? = chartDayLabel(
    viewport = content.viewport,
    offsetSecondsAt = content.offsetSecondsAt,
    locale = content.formatting.locale,
    rangeTemplate = stringResource(R.string.chart_day_range),
    away = content.awayFromLiveEnd,
)

/** Draws [text] in the top gutter, above the plot origin the scope is translated to; it takes no extra height. */
internal fun DrawScope.drawChartDayLabel(text: String, labels: ChartCanvasLabels, topGutterPx: Float) {
    val layout = labels.textMeasurer.measure(text = text, style = labels.style)
    val top = (-topGutterPx + (topGutterPx - layout.size.height) / 2f).coerceAtLeast(-topGutterPx)
    drawText(layout, topLeft = Offset(0f, top))
}
