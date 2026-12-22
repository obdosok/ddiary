package com.ddiary.ui.full.widget

import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.reading.ageTextBetween
import java.util.Locale

private const val LAST_BOLUS_WINDOW_MS = 150 * 60_000L
private const val UNKNOWN = "—"
private const val SEPARATOR = " · "

/** The newest dose of at most 150 minutes ago; a dose time after [nowMs] is ignored. */
fun lastBolusWithinWindow(doses: List<WidgetBolus>, nowMs: Long): WidgetBolus? =
    doses
        .filter { it.timeMs <= nowMs && nowMs - it.timeMs <= LAST_BOLUS_WINDOW_MS && it.units > 0.0 }
        .maxByOrNull { it.timeMs }

/**
 * "IOB 1.2 · COB 24 · 4 U · 35 min": insulin on board with one decimal, carbs on board in whole grams, then the
 * last bolus and its age. A failed snapshot (null or not finite) reads "IOB — · COB —", never 0. Facts about past
 * records only, no advice (spec 10.12).
 */
fun widgetInsulinLine(
    iobUnits: Double?,
    cobGrams: Double?,
    doses: List<WidgetBolus>,
    nowMs: Long,
    labels: WidgetLevelFLabels,
): String {
    val iob = iobUnits?.takeIf { it.isFinite() }?.let { String.format(labels.locale, "%.1f", it) } ?: UNKNOWN
    val cob = cobGrams?.takeIf { it.isFinite() }?.let { String.format(labels.locale, "%.0f", it) } ?: UNKNOWN
    val parts = mutableListOf(
        String.format(Locale.ROOT, labels.iobTemplate, iob),
        String.format(Locale.ROOT, labels.cobTemplate, cob),
    )
    lastBolusWithinWindow(doses, nowMs)?.let { bolus ->
        parts += String.format(
            Locale.ROOT,
            labels.lastBolusTemplate,
            InsulinDoseFormatter(labels.locale).formatDose(InsulinUnits(bolus.units)),
            ageTextBetween(bolus.timeMs, nowMs, labels.display),
        )
    }
    return parts.joinToString(SEPARATOR)
}
