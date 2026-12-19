package com.ddiary.platform.background

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/** Entry points the apps call; [install] runs once in `Application.onCreate`. */
object Background {
    @Volatile private var setup: BackgroundSetup? = null

    fun install(setup: BackgroundSetup) {
        this.setup = setup
    }

    /** Starts the service, or, after a permission grant, lets it start the jobs now allowed. */
    fun start(context: Context) {
        ContextCompat.startForegroundService(context, serviceIntent(context))
    }

    fun stop(context: Context) {
        context.stopService(serviceIntent(context))
        cancelTicks(context)
    }

    internal fun cancelTicks(context: Context) = AndroidAlarmScheduler(context).cancel()

    internal fun requireSetup(): BackgroundSetup =
        checkNotNull(setup) { "Background.install must run in Application.onCreate" }

    internal fun installedSetup(): BackgroundSetup? = setup

    internal fun tickScheduler(context: Context, setup: BackgroundSetup): TickScheduler =
        TickScheduler({ JobSelection.activeJobs(setup) }, AndroidAlarmScheduler(context), setup.clock)

    internal fun tickRunner(context: Context): TickRunner? {
        val setup = setup ?: return null
        return TickRunner(
            jobs = { JobSelection.activeJobs(setup) },
            wakeLock = BoundedWakeLock(context),
            failures = FailureLogger(setup.logger, setup.clock, setup.ids),
            scheduler = tickScheduler(context, setup),
            isEnabled = setup.isEnabled,
        )
    }

    private fun serviceIntent(context: Context) = Intent(context, BackgroundService::class.java)
}
