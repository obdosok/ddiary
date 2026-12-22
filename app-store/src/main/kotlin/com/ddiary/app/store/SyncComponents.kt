package com.ddiary.app.store

import com.ddiary.diary.ConfirmNewSourceInstallationUseCase
import com.ddiary.diary.ObserveSyncStatusUseCase
import com.ddiary.diary.SyncSourceUseCase
import com.ddiary.common.TraceId
import com.ddiary.diary.SyncResult
import com.ddiary.ingest.healthconnect.HealthConnectActivityCursor
import com.ddiary.ingest.healthconnect.HealthConnectSleepCursor
import com.ddiary.ingest.localevents.LocalEventsCursor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Entry points for the companion sync UI (T11.24), sharing the composition root's repositories. */
data class SyncComponents(
    val syncLocalCompanion: SyncSourceUseCase<LocalEventsCursor>,
    val syncHealthConnect: SyncSourceUseCase<HealthConnectActivityCursor>,
    val syncHealthConnectSleep: SyncSourceUseCase<HealthConnectSleepCursor>,
    val observeSyncStatus: ObserveSyncStatusUseCase,
    val confirmNewSourceInstallation: ConfirmNewSourceInstallationUseCase,
    internal val backgroundScope: CoroutineScope,
) {
    /**
     * The Data sources row's Refresh: both Health Connect sources, each with its own cursor and status.
     * The result is the activity source's, so a missing sleep permission never turns it into a failure.
     */
    suspend fun refreshHealthConnect(traceId: TraceId): SyncResult = coroutineScope {
        val sleep = launch { syncHealthConnectSleep(traceId) }
        val activity = syncHealthConnect(traceId)
        sleep.join()
        activity
    }
}
