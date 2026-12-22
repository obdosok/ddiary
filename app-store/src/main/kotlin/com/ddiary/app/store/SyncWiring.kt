package com.ddiary.app.store

import com.ddiary.common.TraceId
import com.ddiary.diary.ActivityEntryService
import com.ddiary.diary.ActivityRepository
import com.ddiary.diary.ConfirmNewSourceInstallationUseCase
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.IngestionRouter
import com.ddiary.diary.InsulinEntryService
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.MealRepository
import com.ddiary.diary.ObserveSyncStatusUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.SleepEntryService
import com.ddiary.diary.SleepRepository
import com.ddiary.diary.SyncCursorRepository
import com.ddiary.diary.SyncCursorStore
import com.ddiary.diary.SyncSourceUseCase
import com.ddiary.domain.PullSource
import com.ddiary.domain.SourceId
import com.ddiary.ingest.healthconnect.HealthConnectActivityCursor
import com.ddiary.ingest.healthconnect.HealthConnectSleepCursor
import com.ddiary.ingest.healthconnect.HealthConnectSleepSource
import com.ddiary.ingest.localevents.LocalEventsCursor
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.composer.ComposerRepositories
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class SyncSources(
    val localCompanion: PullSource<LocalEventsCursor>,
    val healthConnect: PullSource<HealthConnectActivityCursor>,
    val healthConnectSleep: PullSource<HealthConnectSleepCursor>,
)

internal class SyncWiring(val components: SyncComponents, val foregroundTrigger: ForegroundSyncTrigger)

internal fun buildIngestionRouter(
    repositories: ComposerRepositories,
    mealRepository: MealRepository,
    activityRepository: ActivityRepository,
    sleepRepository: SleepRepository,
    logging: LoggingComponents,
): IngestionRouter = IngestionRouter(
    glucose = GlucoseEntryService(
        repository = repositories.glucose,
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
    ),
    insulin = InsulinEntryService(
        repository = repositories.insulin,
        catalogRepository = repositories.insulinCatalog,
        resolveDefaultInsulin = ResolveDefaultInsulinUseCase(
            repositories.insulinCatalog,
            repositories.insulin,
        ),
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
    ),
    meal = MealEntryService(
        repository = mealRepository,
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
    ),
    activity = ActivityEntryService(
        repository = activityRepository,
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
    ),
    sleep = SleepEntryService(
        repository = sleepRepository,
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
    ),
)

/** Each source syncs in its own coroutine so a failing or slow one never holds back the other. */
internal fun buildSyncWiring(
    router: IngestionRouter,
    cursorRepository: SyncCursorRepository,
    sources: SyncSources,
    logging: LoggingComponents,
    scope: CoroutineScope,
): SyncWiring {
    val store = SyncCursorStore(cursorRepository, logging.clock, logging.logger)
    val syncLocalCompanion = SyncSourceUseCase(
        source = SourceId.LOCAL_COMPANION,
        pullSource = sources.localCompanion,
        codec = LocalEventsCursorCodec(),
        router = router,
        store = store,
        scope = scope,
    )
    val syncHealthConnect = SyncSourceUseCase(
        source = SourceId.HEALTH_CONNECT,
        pullSource = sources.healthConnect,
        codec = HealthConnectSyncCursorCodec(),
        router = router,
        store = store,
        scope = scope,
    )
    val syncHealthConnectSleep = SyncSourceUseCase(
        source = HealthConnectSleepSource.SYNC_KEY,
        pullSource = sources.healthConnectSleep,
        codec = HealthConnectSleepSyncCursorCodec(),
        router = router,
        store = store,
        scope = scope,
    )
    val trigger = ForegroundSyncTrigger {
        scope.launch { syncLocalCompanion(TraceId(logging.idGenerator.nextId())) }
        scope.launch { syncHealthConnect(TraceId(logging.idGenerator.nextId())) }
        scope.launch { syncHealthConnectSleep(TraceId(logging.idGenerator.nextId())) }
    }
    val components = SyncComponents(
        syncLocalCompanion = syncLocalCompanion,
        syncHealthConnect = syncHealthConnect,
        syncHealthConnectSleep = syncHealthConnectSleep,
        observeSyncStatus = ObserveSyncStatusUseCase(cursorRepository),
        confirmNewSourceInstallation = ConfirmNewSourceInstallationUseCase(
            cursors = cursorRepository,
            clock = logging.clock,
            logger = logging.logger,
        ),
        backgroundScope = scope,
    )
    return SyncWiring(components, trigger)
}
