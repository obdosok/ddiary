package com.ddiary.ui.chart

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal fun chartMarkerTimeText(utcMs: Long, offsetSeconds: Int, locale: Locale): String {
    val offset = ZoneOffset.ofTotalSeconds(offsetSeconds)
    val localTime = Instant.ofEpochMilli(utcMs).atOffset(offset).toLocalTime()
    return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        .withLocale(locale)
        .format(localTime)
}

internal fun chartMarkerFingerstickDescription(
    point: ChartPoint,
    formatting: ChartFormatting,
    template: String,
): String {
    val time = chartMarkerTimeText(point.utcMs, point.offsetSeconds, formatting.locale)
    val value = formatting.formatter.format(point.value, formatting.unit)
    return formatTemplate(formatting.locale, template, value, time)
}

internal fun chartMarkerMenuLine(
    target: ChartMarkerTarget,
    formatting: ChartFormatting,
    eventLabels: ChartEventLabels,
    menuLabels: ChartMarkerMenuLabels,
): String? = when (target) {
    is ChartMarkerTarget.Event -> chartEventMenuLine(target.marker.event, formatting, eventLabels, menuLabels)
    is ChartMarkerTarget.Fingerstick -> {
        val time = chartMarkerTimeText(target.point.utcMs, target.point.offsetSeconds, formatting.locale)
        val value = formatting.formatter.format(target.point.value, formatting.unit)
        formatTemplate(formatting.locale, menuLabels.fingerstick, value, time)
    }
    is ChartMarkerTarget.Edge, is ChartMarkerTarget.Activity, is ChartMarkerTarget.Sleep -> null
}

private fun chartEventMenuLine(
    event: ChartEvent,
    formatting: ChartFormatting,
    labels: ChartEventLabels,
    menuLabels: ChartMarkerMenuLabels,
): String? {
    val locale = formatting.locale
    val time = chartMarkerTimeText(event.utcMs, event.offsetSeconds, locale)
    return when (event.kind) {
        ChartEventKind.BOLUS -> event.dose?.let { dose ->
            formatTemplate(locale, menuLabels.bolus, doseWithUnit(dose, formatting, labels), time)
        }
        ChartEventKind.BASAL -> event.dose?.let { dose ->
            formatTemplate(locale, menuLabels.basal, doseWithUnit(dose, formatting, labels), time)
        }
        ChartEventKind.MEAL -> chartEventReadoutText(event, formatting, labels)?.let { mealLine ->
            formatTemplate(locale, menuLabels.meal, mealLine, time)
        }
    }
}
