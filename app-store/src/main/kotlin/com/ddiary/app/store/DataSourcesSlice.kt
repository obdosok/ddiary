package com.ddiary.app.store

import androidx.lifecycle.ViewModelProvider
import com.ddiary.ui.screen.settings.DataSourcesDependencies
import com.ddiary.ui.screen.settings.dataSourcesViewModelFactory

/** Builds the Data sources state holder from the composition root's sync components (UI spec 0006). */
internal fun DdiaryApplication.dataSourcesViewModelFactory(): ViewModelProvider.Factory =
    dataSourcesViewModelFactory(
        DataSourcesDependencies(
            syncLocalCompanion = { traceId -> sync.syncLocalCompanion(traceId) },
            observeSyncStatus = { source -> sync.observeSyncStatus(source) },
            confirmNewSourceInstallation = { source, traceId ->
                sync.confirmNewSourceInstallation(source, traceId)
            },
            idGenerator = logging.idGenerator,
            clock = logging.clock,
            logger = logging.logger,
            localDateTimeConverter = localDateTimeConverter,
        ),
    )
