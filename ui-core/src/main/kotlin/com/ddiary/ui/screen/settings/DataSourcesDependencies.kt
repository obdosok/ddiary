package com.ddiary.ui.screen.settings

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.diary.SyncResult
import com.ddiary.diary.SyncStatus
import com.ddiary.domain.SourceId
import com.ddiary.ui.time.LocalDateTimeConverter
import kotlinx.coroutines.flow.Flow

/** Collaborators of the Data sources state holder as plain functions (UI spec 0006). */
data class DataSourcesDependencies(
    val syncLocalCompanion: suspend (TraceId) -> SyncResult,
    val observeSyncStatus: (SourceId) -> Flow<SyncStatus?>,
    val confirmNewSourceInstallation: suspend (SourceId, TraceId) -> Unit,
    val idGenerator: IdGenerator,
    val clock: Clock,
    val logger: Logger,
    val localDateTimeConverter: LocalDateTimeConverter,
)
