package com.ddiary.ui.screen.home

import android.content.res.Resources
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.screen.manualglucose.glucoseDisplay
import java.util.Locale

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
    )
    return viewModelFactory {
        initializer {
            HomeViewModel(
                observeHome = dependencies.observeHome,
                idGenerator = dependencies.idGenerator,
                logger = dependencies.logger,
                time = ManualGlucoseTime(dependencies.clock, dependencies.localDateTimeConverter),
                display = display,
            )
        }
    }
}
