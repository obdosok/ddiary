package com.ddiary.ui.screen.home

import android.content.res.Resources
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.format.GramsFormatter
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.screen.manualglucose.glucoseDisplay
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val MINUTE_MS = 60_000L

/** Builds the Home state holder without referencing `com.ddiary.ui.R` from the app. */
fun homeViewModelFactory(
    resources: Resources,
    dependencies: HomeDependencies,
    locale: Locale,
    displayUnit: DisplayUnit,
): ViewModelProvider.Factory {
    val display = HomeDisplay(
        glucose = glucoseDisplay(resources, locale, displayUnit),
        insulinFormatter = InsulinDoseFormatter(locale),
        insulinUnitLabel = resources.getString(R.string.insulin_unit),
        insulinUnitTemplate = resources.getString(R.string.unit_insulin_value),
        basalCardTitleTemplate = resources.getString(R.string.basal_card_title),
        basalCardDueInTemplate = resources.getString(R.string.basal_card_due_in),
        basalCardOverdueTemplate = resources.getString(R.string.basal_card_overdue),
        ageMinutesTemplate = resources.getString(R.string.age_minutes),
        ageHoursTemplate = resources.getString(R.string.age_hours),
        ageHoursMinutesTemplate = resources.getString(R.string.age_hours_minutes),
        rowMealCarbsTemplate = resources.getString(R.string.history_row_meal_carbs),
        rowCarbsNotSet = resources.getString(R.string.history_row_carbs_not_set),
        sourceCompanion = resources.getString(R.string.history_source_companion),
        subtitleSeparator = resources.getString(R.string.history_row_subtitle_separator),
        gramsFormatter = GramsFormatter(locale),
    )
    return viewModelFactory {
        initializer {
            HomeViewModel(
                dependencies = dependencies,
                time = ManualGlucoseTime(dependencies.clock, dependencies.localDateTimeConverter),
                display = display,
                minuteTicks = minuteTickFlow(),
            )
        }
    }
}

private fun minuteTickFlow(): Flow<Unit> = flow {
    while (true) {
        delay(MINUTE_MS)
        emit(Unit)
    }
}
