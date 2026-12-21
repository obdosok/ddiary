package com.ddiary.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import java.util.Locale

internal fun formatAge(
    age: HomeAge,
    minutesTemplate: String,
    hoursTemplate: String,
    hoursMinutesTemplate: String,
): String = when (age) {
    is HomeAge.Minutes -> formatTemplate(minutesTemplate, age.minutes)
    is HomeAge.Hours -> formatTemplate(hoursTemplate, age.hours)
    is HomeAge.HoursMinutes -> formatTemplate(hoursMinutesTemplate, age.hours, age.minutes)
}

/** [short] is the stat tiles' "1 h 10 m" form from 1 hour; every other screen keeps "1 h 10 min" (D319). */
@Composable
internal fun ageText(age: HomeAge, short: Boolean = false): String = formatAge(
    age = age,
    minutesTemplate = stringResource(R.string.age_minutes),
    hoursTemplate = stringResource(R.string.age_hours),
    hoursMinutesTemplate = stringResource(if (short) R.string.age_hours_minutes_short else R.string.age_hours_minutes),
)

internal fun formatTemplate(template: String, vararg args: Any): String =
    String.format(Locale.ROOT, template, *args)
