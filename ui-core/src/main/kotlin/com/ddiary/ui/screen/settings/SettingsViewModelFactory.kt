package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.ui.format.InsulinDoseFormatter
import java.util.Locale

/** Builds the Settings state holder without referencing `com.ddiary.ui.R` from the app. */
fun settingsViewModelFactory(dependencies: SettingsDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            SettingsViewModel(
                observeDisplayUnit = dependencies.observeDisplayUnit,
                updateDisplayUnit = dependencies.updateDisplayUnit,
                observeInsulinCatalog = dependencies.observeInsulinCatalog,
                idGenerator = dependencies.idGenerator,
                observeBasalSchedule = dependencies.observeBasalSchedule,
            )
        }
    }

fun insulinCatalogViewModelFactory(dependencies: SettingsDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            InsulinCatalogViewModel(observeInsulinCatalog = dependencies.observeInsulinCatalog)
        }
    }

fun insulinEditViewModelFactory(dependencies: SettingsDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            InsulinEditViewModel(
                addCustomInsulin = dependencies.addCustomInsulin,
                editCustomInsulin = dependencies.editCustomInsulin,
                hideCustomInsulin = dependencies.hideCustomInsulin,
                observeInsulinCatalog = dependencies.observeInsulinCatalog,
                idGenerator = dependencies.idGenerator,
                savedStateHandle = createSavedStateHandle(),
            )
        }
    }

fun injectionSitesViewModelFactory(dependencies: SettingsDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            InjectionSitesViewModel(
                observeInjectionSites = dependencies.observeInjectionSites,
                observeDefaultInjectionSite = dependencies.observeDefaultInjectionSite,
                setDefaultInjectionSite = dependencies.setDefaultInjectionSite,
                idGenerator = dependencies.idGenerator,
            )
        }
    }

fun siteEditViewModelFactory(dependencies: SettingsDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            SiteEditViewModel(
                addCustomSite = dependencies.addCustomSite,
                renameCustomSite = dependencies.renameCustomSite,
                hideCustomSite = dependencies.hideCustomSite,
                observeInjectionSites = dependencies.observeInjectionSites,
                idGenerator = dependencies.idGenerator,
                savedStateHandle = createSavedStateHandle(),
            )
        }
    }

fun basalScheduleViewModelFactory(
    dependencies: SettingsDependencies,
    locale: Locale,
): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            BasalScheduleViewModel(
                observeBasalSchedule = dependencies.observeBasalSchedule,
                saveBasalSchedule = dependencies.saveBasalSchedule,
                observeInsulinCatalog = dependencies.observeInsulinCatalog,
                resolveDefaultInsulin = dependencies.resolveDefaultInsulin,
                formatter = InsulinDoseFormatter(locale),
                idGenerator = dependencies.idGenerator,
            )
        }
    }
