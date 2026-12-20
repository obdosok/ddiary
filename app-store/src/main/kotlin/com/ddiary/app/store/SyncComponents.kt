package com.ddiary.app.store

import com.ddiary.diary.ConfirmNewSourceInstallationUseCase
import com.ddiary.diary.ObserveSyncStatusUseCase
import com.ddiary.diary.SyncSourceUseCase
import com.ddiary.ingest.healthconnect.HealthConnectActivityCursor
import com.ddiary.ingest.localevents.LocalEventsCursor
import kotlinx.coroutines.CoroutineScope

/** Entry points for the companion sync UI (T11.24), sharing the composition root's repositories. */
data class SyncComponents(
    val syncLocalCompanion: SyncSourceUseCase<LocalEventsCursor>,
    val syncHealthConnect: SyncSourceUseCase<HealthConnectActivityCursor>,
    val observeSyncStatus: ObserveSyncStatusUseCase,
    val confirmNewSourceInstallation: ConfirmNewSourceInstallationUseCase,
    internal val backgroundScope: CoroutineScope,
)
