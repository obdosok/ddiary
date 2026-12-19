package com.ddiary.ui.reading

import android.content.res.Resources
import com.ddiary.diary.GlucoseReading
import com.ddiary.ui.R
import com.ddiary.ui.screen.home.HeaderSourceTrend
import com.ddiary.ui.screen.home.HomeHeaderFreshness
import com.ddiary.ui.screen.home.HomeHeaderSource
import com.ddiary.ui.screen.home.NO_VALUE
import com.ddiary.ui.screen.home.contentDescriptionNoSourceTemplate
import com.ddiary.ui.screen.home.contentDescriptionTemplate
import com.ddiary.ui.screen.home.formatAge
import com.ddiary.ui.screen.home.mapHeaderReading

/**
 * The latest reading as text with the Home header's formatting, arrow and freshness rules
 * (UI spec 0006); [arrowText] is non-null only when the source sent a trend.
 */
data class LatestReadingSummary(
    val valueText: String,
    val unitText: String,
    val arrowText: String?,
    val ageText: String,
    val freshness: HomeHeaderFreshness,
    val source: HomeHeaderSource,
)

/** Header content description (UI spec 0006 section 7) for a read surface that has no composition. */
fun LatestReadingSummary.contentDescription(resources: Resources): String {
    val value = if (freshness == HomeHeaderFreshness.NO_DATA) NO_VALUE else valueText
    val spokenAge = resources.getString(R.string.home_tile_age_ago, ageText)
    val stale = freshness == HomeHeaderFreshness.STALE
    val trend = arrowText != null && freshness != HomeHeaderFreshness.NO_DATA
    val sourceText = when (source) {
        HomeHeaderSource.COMPANION -> resources.getString(R.string.history_source_companion)
        HomeHeaderSource.FINGERSTICK -> resources.getString(R.string.history_row_fingerstick)
        HomeHeaderSource.OTHER -> null
    }
    return if (sourceText == null) {
        resources.getString(contentDescriptionNoSourceTemplate(stale, trend), value, unitText, spokenAge)
    } else {
        resources.getString(contentDescriptionTemplate(stale, trend), value, unitText, sourceText, spokenAge)
    }
}

fun summarizeLatestReading(
    reading: GlucoseReading,
    nowMs: Long,
    display: ReadingSummaryDisplay,
    sourceTrend: HeaderSourceTrend? = null,
): LatestReadingSummary {
    val header = mapHeaderReading(reading, nowMs, display.glucose, sourceTrend = sourceTrend)
    return LatestReadingSummary(
        valueText = header.valueText,
        unitText = header.unitText,
        arrowText = header.sourceTrend?.arrowText,
        ageText = formatAge(
            age = header.age,
            minutesTemplate = display.ageMinutesTemplate,
            hoursTemplate = display.ageHoursTemplate,
            hoursMinutesTemplate = display.ageHoursMinutesTemplate,
        ),
        freshness = header.freshness,
        source = header.source,
    )
}
