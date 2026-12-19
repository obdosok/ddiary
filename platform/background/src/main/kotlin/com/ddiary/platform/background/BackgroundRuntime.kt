package com.ddiary.platform.background

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

internal class BackgroundRuntime(
    private val setup: BackgroundSetup,
    private val host: ForegroundHost,
    private val scheduler: TickScheduler,
    private val failures: FailureLogger,
    private val scope: CoroutineScope,
) {
    private val started = mutableSetOf<BackgroundJob>()
    private var contentJob: Job? = null

    @Volatile private var typeMask = 0

    @Volatile private var latest = setup.content.initial

    /** Idempotent: calling it again after a permission grant starts the jobs now allowed. */
    fun start() {
        typeMask = JobSelection.serviceTypeMask(
            JobSelection.allowedTypes(setup.jobs, setup.isTypeAllowed),
        )
        host.show(typeMask, latest)
        for (job in JobSelection.activeJobs(setup)) {
            if (started.add(job)) startJob(job)
        }
        if (contentJob == null) contentJob = scope.launch { renderUpdates() }
        scheduler.arm()
    }

    fun stop() {
        scope.cancel()
        scheduler.cancel()
    }

    private fun startJob(job: BackgroundJob) {
        failures.guard(FailureLogger.JOB_START_FAILED) { job.onStart(scope) }
    }

    private suspend fun renderUpdates() {
        failures.guard(FailureLogger.CONTENT_FAILED) {
            setup.content.updates.collect {
                latest = it
                host.show(typeMask, it)
            }
        }
    }
}
