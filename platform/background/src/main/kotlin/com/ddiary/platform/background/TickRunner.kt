package com.ddiary.platform.background

internal class TickRunner(
    private val jobs: () -> List<BackgroundJob>,
    private val wakeLock: BoundedWakeLock,
    private val failures: FailureLogger,
    private val scheduler: TickScheduler,
) {
    /** Runs every job in order under the wake lock; the next tick is armed in every outcome. */
    suspend fun runTick() {
        try {
            failures.guard(FailureLogger.TICK_FAILED) {
                wakeLock.withLock(WAKE_LOCK_TAG) {
                    for (job in jobs()) failures.guard(FailureLogger.JOB_FAILED) { job.onTick() }
                }
            }
        } finally {
            scheduler.arm()
        }
    }

    private companion object {
        const val WAKE_LOCK_TAG = "tick"
    }
}
