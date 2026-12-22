package com.ddiary.app.store

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.data.SqlDelightSyncCursorRepository
import com.ddiary.data.db.LevelADatabase
import com.ddiary.ingest.healthconnect.HealthConnectActivitySource
import com.ddiary.ingest.healthconnect.HealthConnectClientReader
import com.ddiary.ingest.healthconnect.HealthConnectSleepSource
import com.ddiary.ingest.localevents.LocalEventsSource
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.composer.ComposerRepositories
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

internal fun Application.syncSlice(
    database: LevelADatabase,
    repositories: ComposerRepositories,
    diary: DiaryRepositories,
    logging: LoggingComponents,
    localOffsetResolver: LocalOffsetResolver,
): SyncComponents {
    val healthConnectReader = HealthConnectClientReader(applicationContext)
    val cursorRepository = SqlDelightSyncCursorRepository(database, Dispatchers.IO)
    val wiring = buildSyncWiring(
        router = buildIngestionRouter(repositories, diary.meals, diary.activity, diary.sleep, logging),
        cursorRepository = cursorRepository,
        sources = SyncSources(
            localCompanion = LocalEventsSource(HttpClient(Android), localOffsetResolver),
            healthConnect = HealthConnectActivitySource(healthConnectReader),
            healthConnectSleep = HealthConnectSleepSource(healthConnectReader),
        ),
        logging = logging,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )
    registerActivityLifecycleCallbacks(ForegroundSyncLifecycleCallbacks(wiring.foregroundTrigger))
    return wiring.components
}

internal class ForegroundSyncLifecycleCallbacks(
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
