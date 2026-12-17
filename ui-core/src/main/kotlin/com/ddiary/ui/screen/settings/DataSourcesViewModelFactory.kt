package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime

/** Builds the Data sources state holder from plain dependencies; no Android context needed. */
fun dataSourcesViewModelFactory(dependencies: DataSourcesDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            DataSourcesViewModel(
                syncLocalCompanion = dependencies.syncLocalCompanion,
                observeSyncStatus = dependencies.observeSyncStatus,
                confirmNewSourceInstallation = dependencies.confirmNewSourceInstallation,
                idGenerator = dependencies.idGenerator,
                time = ManualGlucoseTime(dependencies.clock, dependencies.localDateTimeConverter),
                logger = dependencies.logger,
            )
        }
    }
