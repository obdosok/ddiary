package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/** Builds the Health Connect row state holder from plain dependencies; no Android context needed. */
fun healthConnectSourceViewModelFactory(
    dependencies: HealthConnectSourceDependencies,
): ViewModelProvider.Factory = viewModelFactory {
    initializer { HealthConnectSourceViewModel(dependencies) }
}
