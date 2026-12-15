package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/** Builds the Settings state holder without referencing `com.ddiary.ui.R` from the app. */
fun settingsViewModelFactory(dependencies: SettingsDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            SettingsViewModel(
                observeDisplayUnit = dependencies.observeDisplayUnit,
                updateDisplayUnit = dependencies.updateDisplayUnit,
                observeInsulinCatalog = dependencies.observeInsulinCatalog,
                idGenerator = dependencies.idGenerator,
            )
        }
    }

fun insulinCatalogViewModelFactory(dependencies: SettingsDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            InsulinCatalogViewModel(observeInsulinCatalog = dependencies.observeInsulinCatalog)
        }
    }
