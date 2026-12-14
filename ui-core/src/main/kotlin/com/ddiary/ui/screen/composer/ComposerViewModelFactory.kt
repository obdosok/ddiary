package com.ddiary.ui.screen.composer

import android.content.res.Resources
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDependencies
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.screen.manualglucose.glucoseDisplay
import java.util.Locale

/** Builds the composer sheet state holder without referencing `com.ddiary.ui.R` from the app. */
fun composerViewModelFactory(
    resources: Resources,
    dependencies: ManualGlucoseDependencies,
    locale: Locale,
    displayUnit: DisplayUnit,
): ViewModelProvider.Factory {
    val display = glucoseDisplay(resources, locale, displayUnit)
    return viewModelFactory {
        initializer {
            ComposerViewModel(
                entryService = dependencies.entryService,
                idGenerator = dependencies.idGenerator,
                logger = dependencies.logger,
                time = ManualGlucoseTime(dependencies.clock, dependencies.localDateTimeConverter),
                display = display,
            )
        }
    }
}
