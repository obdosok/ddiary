package com.ddiary.ui.chart

import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.InsulinDoseFormatter
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.util.Locale

internal const val MARKER_LABEL_PADDING_DP = 4
private const val HALF = 2f
private const val ZERO = 0f

/**
 * Pure layout of chart event markers: visible events in time/id order, lane by kind, label text
 * within the 24 h span, and greedy label thinning per lane using supplied label widths so labels
 * do not collide. Markers themselves are never thinned; taps use [ChartMarkerTarget] hit areas.
 */
class ChartMarkers(
    geometry: ChartGeometry,
    events: List<ChartEvent>,
    formatting: ChartFormatting,
    labels: ChartEventLabels,
    labelWidthsPx: Map<String, Float>,
    labelPaddingPx: Float,
) {
    val markers: List<ChartMarker> = layoutChartMarkers(
        geometry = geometry,
        events = events,
        formatting = formatting,
        labels = labels,
        labelLayout = MarkerLabelLayout(labelWidthsPx, labelPaddingPx),
    )
}

private data class MarkerLabelLayout(
    val widthsPx: Map<String, Float>,
    val paddingPx: Float,
)

private data class RawMarker(
    val event: ChartEvent,
    val x: Float,
    val lane: ChartMarkerLane,
    val label: String?,
)

private fun layoutChartMarkers(
    geometry: ChartGeometry,
    events: List<ChartEvent>,
    formatting: ChartFormatting,
    labels: ChartEventLabels,
    labelLayout: MarkerLabelLayout,
): List<ChartMarker> {
    val viewport = geometry.viewport
    val labelAllowed = viewport.spanMillis <= ChartSpan.TWENTY_FOUR_HOURS.millis
    val raw = events
        .filter { it.utcMs in viewport.startUtcMs..viewport.endUtcMs }
        .sortedWith(compareBy<ChartEvent> { it.utcMs }.thenBy { it.id })
        .map { event ->
            RawMarker(
                event = event,
                x = geometry.xFor(event.utcMs),
                lane = chartMarkerLane(event.kind),
                label = if (labelAllowed) chartMarkerLabel(event, formatting, labels) else null,
            )
        }
    val lastLabelRight = mutableMapOf<ChartMarkerLane, Float>()
    return raw.map { marker ->
        val keptLabel = marker.label?.takeIf { text ->
            val width = labelLayout.widthsPx[text] ?: ZERO
            val maxLeft = (geometry.size.width - width).coerceAtLeast(ZERO)
            val left = (marker.x - width / HALF).coerceIn(ZERO, maxLeft)
            val lastRight = lastLabelRight[marker.lane]
            if (lastRight != null && left < lastRight + labelLayout.paddingPx) {
                false
            } else {
                lastLabelRight[marker.lane] = left + width
                true
            }
        }
        ChartMarker(event = marker.event, x = marker.x, lane = marker.lane, label = keptLabel)
    }
}

internal fun chartMarkerLane(kind: ChartEventKind): ChartMarkerLane = when (kind) {
    ChartEventKind.BOLUS, ChartEventKind.BASAL -> ChartMarkerLane.TOP
    ChartEventKind.MEAL -> ChartMarkerLane.BOTTOM
}

internal fun chartMarkerLabel(
    event: ChartEvent,
    formatting: ChartFormatting,
    labels: ChartEventLabels,
): String? = when (event.kind) {
    ChartEventKind.BOLUS, ChartEventKind.BASAL -> event.dose?.let { dose ->
        formatTemplate(formatting.locale, labels.doseUnit, insulinDoseText(dose, formatting.locale))
    }
    ChartEventKind.MEAL -> event.carbsGrams?.let { carbs ->
        formatTemplate(formatting.locale, labels.carbsUnit, gramText(carbs, formatting.locale))
    }
}

internal fun chartEventReadoutText(
    event: ChartEvent,
    formatting: ChartFormatting,
    labels: ChartEventLabels,
): String? = when (event.kind) {
    ChartEventKind.BOLUS -> event.dose?.let { dose ->
        formatTemplate(formatting.locale, labels.bolus, doseWithUnit(dose, formatting, labels))
    }
    ChartEventKind.BASAL -> event.dose?.let { dose ->
        formatTemplate(formatting.locale, labels.basal, doseWithUnit(dose, formatting, labels))
    }
    ChartEventKind.MEAL -> event.mealText?.let { text ->
        val carbs = event.carbsGrams?.let { grams ->
            formatTemplate(formatting.locale, labels.carbsUnit, gramText(grams, formatting.locale))
        } ?: labels.mealNoCarbs
        formatTemplate(formatting.locale, labels.meal, text, carbs)
    }
}

internal fun doseWithUnit(
    dose: InsulinUnits,
    formatting: ChartFormatting,
    labels: ChartEventLabels,
): String = formatTemplate(
    formatting.locale,
    labels.doseUnit,
    insulinDoseText(dose, formatting.locale),
)

internal fun insulinDoseText(dose: InsulinUnits, locale: Locale): String =
    InsulinDoseFormatter(locale).formatDose(dose)

private fun gramText(grams: Double, locale: Locale): String {
    val plain = BigDecimal.valueOf(grams).stripTrailingZeros().toPlainString()
    return plain.replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)
}

internal fun formatTemplate(locale: Locale, template: String, vararg args: String): String =
    String.format(locale, template, *args)
