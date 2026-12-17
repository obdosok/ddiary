package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/** Builds the Data sources state holder from plain dependencies; no Android context needed. */
fun dataSourcesViewModelFactory(dependencies: DataSourcesDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            DataSourcesViewModel(
                syncLocalCompanion = dependencies.syncLocalCompanion,
                observeSyncStatus = dependencies.observeSyncStatus,
                confirmNewSourceInstallation = dependencies.confirmNewSourceInstallation,
                idGenerator = dependencies.idGenerator,
                clock = dependencies.clock,
                logger = dependencies.logger,
            )
        }
    }
