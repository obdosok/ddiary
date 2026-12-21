package com.ddiary.ui.full.widget

import android.content.res.Resources
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.full.R
import com.ddiary.ui.reading.ReadingSummaryDisplay
import com.ddiary.ui.reading.ageTextBetween
import java.util.Locale

private const val LAST_BOLUS_WINDOW_MS = 150 * 60_000L
private const val UNKNOWN = "—"
private const val SEPARATOR = " · "

/** A rapid-acting dose that is not an air shot; basal and air shots never reach this type (UI spec 0015 section 2). */
data class WidgetBolus(val timeMs: Long, val units: Double)

/** Localized copy of the insulin line and of the forecast footer; [display] carries the shared age templates. */
data class WidgetLevelFLabels(
    val iobTemplate: String,
    val lastBolusTemplate: String,
    val forecastCaption: String,
    val forecastCaptionShort: String,
    val display: ReadingSummaryDisplay,
    val locale: Locale,
)

fun widgetLevelFLabels(resources: Resources, locale: Locale, display: ReadingSummaryDisplay) = WidgetLevelFLabels(
    iobTemplate = resources.getString(R.string.widget_iob),
    lastBolusTemplate = resources.getString(R.string.widget_last_bolus),
    forecastCaption = resources.getString(R.string.widget_forecast_caption),
    forecastCaptionShort = resources.getString(R.string.widget_forecast_caption_short),
    display = display,
    locale = locale,
)

/** The newest dose of at most 150 minutes ago; a dose time after [nowMs] is ignored. */
fun lastBolusWithinWindow(doses: List<WidgetBolus>, nowMs: Long): WidgetBolus? =
    doses
        .filter { it.timeMs <= nowMs && nowMs - it.timeMs <= LAST_BOLUS_WINDOW_MS && it.units > 0.0 }
        .maxByOrNull { it.timeMs }

/**
 * "IOB 1.2 · 4 U · 35 min": insulin on board with one decimal, then the last bolus and its age. A failed snapshot
 * ([iobUnits] null or not finite) reads "IOB —", never 0. A fact about past doses only, no advice (spec 10.12).
 */
fun widgetInsulinLine(iobUnits: Double?, doses: List<WidgetBolus>, nowMs: Long, labels: WidgetLevelFLabels): String {
    val iob = iobUnits?.takeIf { it.isFinite() }?.let { String.format(labels.locale, "%.1f", it) } ?: UNKNOWN
    val parts = mutableListOf(String.format(Locale.ROOT, labels.iobTemplate, iob))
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
