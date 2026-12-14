package com.ddiary.ui.screen.manualglucose

import android.content.res.Resources
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.composer.ComposerViewModel
import java.util.Locale

/**
 * Builds the Manual Glucose screen and composer state holders and reads the unit labels from
 * `:ui-core` resources, so the composition root never references `com.ddiary.ui.R`
 * (docs/specs/0006-ui-core.md).
 */
fun manualGlucoseViewModelFactory(
    resources: Resources,
    dependencies: ManualGlucoseDependencies,
    locale: Locale,
    displayUnit: DisplayUnit,
): ViewModelProvider.Factory {
    val display = glucoseDisplay(resources, locale, displayUnit)
    return viewModelFactory {
        initializer {
            ManualGlucoseViewModel(
                entryService = dependencies.entryService,
                observeReadings = dependencies.observeReadings,
                idGenerator = dependencies.idGenerator,
                logger = dependencies.logger,
                time = ManualGlucoseTime(dependencies.clock, dependencies.localDateTimeConverter),
                display = display,
            )
        }
    }
}

/** Builds the composer sheet state holder on the same diary slice as the EP01 screen. */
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

private fun glucoseDisplay(resources: Resources, locale: Locale, displayUnit: DisplayUnit): ManualGlucoseDisplay {
    val labels = UnitLabels(
        mgDl = resources.getString(R.string.manual_glucose_unit_mg_dl),
        mmolL = resources.getString(R.string.manual_glucose_unit_mmol_l),
    )
    return ManualGlucoseDisplay(unit = displayUnit, formatter = GlucoseFormatter(locale, labels))
}
