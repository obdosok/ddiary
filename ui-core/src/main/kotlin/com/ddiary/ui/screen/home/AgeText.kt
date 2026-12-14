package com.ddiary.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R

@Composable
internal fun ageText(age: HomeAge): String = when (age) {
    is HomeAge.Minutes -> stringResource(R.string.age_minutes, age.minutes)
    is HomeAge.Hours -> stringResource(R.string.age_hours, age.hours)
    is HomeAge.HoursMinutes -> stringResource(R.string.age_hours_minutes, age.hours, age.minutes)
}
