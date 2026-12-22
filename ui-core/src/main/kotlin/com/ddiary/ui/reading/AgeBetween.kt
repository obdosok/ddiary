package com.ddiary.ui.reading

import com.ddiary.ui.screen.home.ageBetweenUtcMs
import com.ddiary.ui.screen.home.formatAge

/** "35 min" or "1 h 5 min": the age text of the reading header for any event, so a widget line reads the same. */
fun ageTextBetween(earlierMs: Long, laterMs: Long, display: ReadingSummaryDisplay): String = formatAge(
    age = ageBetweenUtcMs(earlierMs, laterMs),
    minutesTemplate = display.ageMinutesTemplate,
    hoursTemplate = display.ageHoursTemplate,
    hoursMinutesTemplate = display.ageHoursMinutesTemplate,
)
