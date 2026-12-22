package com.ddiary.ui.screen.settings

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.diary.SyncResult
import com.ddiary.diary.SyncStatus
import com.ddiary.domain.SourceId
import kotlinx.coroutines.flow.Flow

/** Collaborators of the Health Connect row state holder as plain functions (UI spec 0018). */
data class HealthConnectSourceDependencies(
    val availability: suspend () -> HealthConnectAvailability,
    val hasPermissions: suspend () -> Boolean,
    val hasSleepPermission: suspend () -> Boolean,
    val syncHealthConnect: suspend (TraceId) -> SyncResult,
    val observeSyncStatus: (SourceId) -> Flow<SyncStatus?>,
    val idGenerator: IdGenerator,
    val clock: Clock,
    val logger: Logger,
)
