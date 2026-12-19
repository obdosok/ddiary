package com.ddiary.ui.reading

import android.content.res.Resources
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import com.ddiary.ui.screen.manualglucose.glucoseDisplay
import java.util.Locale

/** Localized copy a read surface (widget, notification) needs to format the latest reading. */
data class ReadingSummaryDisplay(
    val glucose: ManualGlucoseDisplay,
    val ageMinutesTemplate: String,
    val ageHoursTemplate: String,
    val ageHoursMinutesTemplate: String,
)

fun readingSummaryDisplay(resources: Resources, locale: Locale, unit: DisplayUnit): ReadingSummaryDisplay =
    ReadingSummaryDisplay(
        glucose = glucoseDisplay(resources, locale, unit),
        ageMinutesTemplate = resources.getString(R.string.age_minutes),
        ageHoursTemplate = resources.getString(R.string.age_hours),
        ageHoursMinutesTemplate = resources.getString(R.string.age_hours_minutes),
    )
