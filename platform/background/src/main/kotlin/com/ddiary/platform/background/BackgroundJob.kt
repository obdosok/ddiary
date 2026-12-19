package com.ddiary.platform.background

import kotlinx.coroutines.CoroutineScope

/**
 * Work an app registers once in its composition root (ADR 0009 Decision 1). The module knows
 * nothing about what a job does.
 */
interface BackgroundJob {
    val foregroundTypes: Set<ForegroundType>
        get() = setOf(ForegroundType.SPECIAL_USE)

    /** Longest wait until the next tick this job accepts; read again after every tick. */
    val maxTickIntervalMs: Long

    /** Called on every tick while the tick's wake lock is held. */
    suspend fun onTick()

    /** Long-lived jobs start here; [scope] is cancelled when the service stops. */
    fun onStart(scope: CoroutineScope) = Unit
}
