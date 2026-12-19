package com.ddiary.cgmdirect

import com.ddiary.platform.background.BoundedWakeLock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

private const val CODE_WAKE_LOCK_FAILED = "cgm_direct.stream_wake_lock_failed"
private const val WAKE_LOCK_TAG = "ble_setup"

/** Holds [BoundedWakeLock] for the machine's acquire and release commands; its own timeout bounds a missed release. */
internal class WakeLockKeeper(
    private val scope: CoroutineScope,
    private val wakeLock: BoundedWakeLock,
    private val log: CgmLog,
) {
    private var release: CompletableDeferred<Unit>? = null

    fun acquire() {
        val pending = CompletableDeferred<Unit>()
        release = pending
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                wakeLock.withLock(WAKE_LOCK_TAG, BleSessionMachine.WAKE_LOCK_MAX_MS) { pending.await() }
            } catch (e: SecurityException) {
                log.event(CODE_WAKE_LOCK_FAILED, error = e)
            }
        }
    }

    fun release() {
        release?.complete(Unit)
        release = null
    }
}
