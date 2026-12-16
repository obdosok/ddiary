package com.ddiary.app.store

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.TraceId
import com.ddiary.data.SqlDelightMealRepository
import com.ddiary.data.SqlDelightSyncCursorRepository
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.ConfirmNewSourceInstallationUseCase
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.IngestionRouter
import com.ddiary.diary.InsulinEntryService
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.ObserveSyncStatusUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.SyncCursorStore
import com.ddiary.diary.SyncSourceUseCase
import com.ddiary.domain.SourceId
import com.ddiary.ingest.localevents.LocalEventsSource
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.composer.ComposerRepositories
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal fun syncSlice(
    application: Application,
    database: LevelADatabase,
    repositories: ComposerRepositories,
    logging: LoggingComponents,
    localOffsetResolver: LocalOffsetResolver,
): SyncComponents {
    val cursorRepository = SqlDelightSyncCursorRepository(database, Dispatchers.IO)
    val router = IngestionRouter(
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
            repository = SqlDelightMealRepository(database, Dispatchers.IO),
            clock = logging.clock,
            idGenerator = logging.idGenerator,
            logger = logging.logger,
        ),
    )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val syncLocalCompanion = SyncSourceUseCase(
        source = SourceId.LOCAL_COMPANION,
        pullSource = LocalEventsSource(HttpClient(Android), localOffsetResolver),
        codec = LocalEventsCursorCodec(),
        router = router,
        store = SyncCursorStore(cursorRepository, logging.clock, logging.logger),
        scope = scope,
    )
    val trigger = ForegroundSyncTrigger {
        scope.launch { syncLocalCompanion(TraceId(logging.idGenerator.nextId())) }
    }
    application.registerActivityLifecycleCallbacks(ForegroundSyncLifecycleCallbacks(trigger))
    return SyncComponents(
        syncLocalCompanion = syncLocalCompanion,
        observeSyncStatus = ObserveSyncStatusUseCase(cursorRepository),
        confirmNewSourceInstallation = ConfirmNewSourceInstallationUseCase(
            cursors = cursorRepository,
            clock = logging.clock,
            logger = logging.logger,
        ),
    )
}

private class ForegroundSyncLifecycleCallbacks(
    private val trigger: ForegroundSyncTrigger,
) : Application.ActivityLifecycleCallbacks {
    override fun onActivityStarted(activity: Activity) = trigger.onActivityStarted()

    override fun onActivityStopped(activity: Activity) = trigger.onActivityStopped()

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
