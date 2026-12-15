package com.ddiary.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R

@Composable
internal fun spokenUnits(pluralCount: Int, doseText: String): String =
    pluralStringResource(R.plurals.home_tile_insulin_units, pluralCount, doseText)

@Composable
internal fun spokenDuration(age: HomeAge): String = when (age) {
    is HomeAge.Minutes -> pluralStringResource(R.plurals.home_tile_age_minutes, age.minutes, age.minutes)
    is HomeAge.Hours -> pluralStringResource(R.plurals.home_tile_age_hours, age.hours, age.hours)
    is HomeAge.HoursMinutes -> {
        val hours = pluralStringResource(R.plurals.home_tile_age_hours, age.hours, age.hours)
        val minutes = pluralStringResource(R.plurals.home_tile_age_minutes, age.minutes, age.minutes)
        "$hours $minutes"
    }
}

@Composable
internal fun spokenAge(age: HomeAge): String = when (age) {
    is HomeAge.Minutes -> {
        val minutes = pluralStringResource(R.plurals.home_tile_age_minutes, age.minutes, age.minutes)
        stringResource(R.string.home_tile_age_ago, minutes)
    }
    is HomeAge.Hours -> {
        val hours = pluralStringResource(R.plurals.home_tile_age_hours, age.hours, age.hours)
        stringResource(R.string.home_tile_age_ago, hours)
    }
    is HomeAge.HoursMinutes -> {
        val hours = pluralStringResource(R.plurals.home_tile_age_hours, age.hours, age.hours)
        val minutes = pluralStringResource(R.plurals.home_tile_age_minutes, age.minutes, age.minutes)
        stringResource(R.string.home_tile_age_hours_minutes_ago, hours, minutes)
    }
}
