package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/** Builds the AI settings state holder from plain dependencies; no Android context needed. */
fun aiSettingsViewModelFactory(dependencies: AiSettingsDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            AiSettingsViewModel(
                settings = dependencies.settings,
                access = dependencies.access,
                idGenerator = dependencies.idGenerator,
                clock = dependencies.clock,
                logger = dependencies.logger,
            )
        }
    }
