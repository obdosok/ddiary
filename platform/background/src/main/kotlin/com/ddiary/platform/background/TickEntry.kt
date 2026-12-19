package com.ddiary.platform.background

/** What a tick does before its jobs: honor the setting and revive a service the system did not restart. */
internal class TickEntry(
    private val isEnabled: () -> Boolean,
    private val cancelTicks: () -> Unit,
    private val revive: () -> Unit,
    private val failures: FailureLogger,
    private val runner: TickRunner,
) {
    suspend fun run() {
        if (!isEnabled()) {
            cancelTicks()
            return
        }
        // Starting a foreground service is allowed from an exact alarm; start is idempotent.
        failures.guard(FailureLogger.REVIVE_FAILED) { revive() }
        runner.runTick()
    }
}
