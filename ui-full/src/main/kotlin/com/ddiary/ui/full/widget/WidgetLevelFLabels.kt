package com.ddiary.ui.full.widget

import android.content.res.Resources
import com.ddiary.ui.full.R
import com.ddiary.ui.reading.ReadingSummaryDisplay
import java.util.Locale

/** Localized copy of the insulin line and of the forecast footer; [display] carries the shared age templates. */
data class WidgetLevelFLabels(
    val iobTemplate: String,
    val cobTemplate: String,
    val lastBolusTemplate: String,
    val forecastCaption: String,
    val forecastCaptionShort: String,
    val display: ReadingSummaryDisplay,
    val locale: Locale,
)

fun widgetLevelFLabels(resources: Resources, locale: Locale, display: ReadingSummaryDisplay) = WidgetLevelFLabels(
    iobTemplate = resources.getString(R.string.widget_iob),
    cobTemplate = resources.getString(R.string.widget_cob),
    lastBolusTemplate = resources.getString(R.string.widget_last_bolus),
    forecastCaption = resources.getString(R.string.widget_forecast_caption),
    forecastCaptionShort = resources.getString(R.string.widget_forecast_caption_short),
    display = display,
    locale = locale,
)
