package com.ddiary.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R

@Composable
internal fun headerContentDescription(reading: HomeHeaderReading): String {
    val valueText = if (reading.freshness == HomeHeaderFreshness.NO_DATA) NO_VALUE else reading.valueText
    val sourceText = when (reading.source) {
        HomeHeaderSource.COMPANION -> stringResource(R.string.history_source_companion)
        HomeHeaderSource.FINGERSTICK -> stringResource(R.string.history_row_fingerstick)
    }
    val stale = reading.freshness == HomeHeaderFreshness.STALE
    val trend = reading.sourceTrend != null && reading.freshness != HomeHeaderFreshness.NO_DATA
    val template = contentDescriptionTemplate(stale, trend)
    return stringResource(template, valueText, reading.unitText, sourceText, spokenAge(reading.age))
}

private fun contentDescriptionTemplate(stale: Boolean, trend: Boolean): Int = when {
    stale && trend -> R.string.header_content_description_stale_trend
    stale -> R.string.header_content_description_stale
    trend -> R.string.header_content_description_trend
    else -> R.string.header_content_description
}

internal const val NO_VALUE = "\u2014"
