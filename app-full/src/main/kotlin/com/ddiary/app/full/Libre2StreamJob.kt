package com.ddiary.app.full

import com.ddiary.cgmdirect.Libre2Stream
import com.ddiary.cgmdirect.StreamWakeLock
import com.ddiary.platform.background.BackgroundJob
import com.ddiary.platform.background.BoundedWakeLock
import com.ddiary.platform.background.ForegroundType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

private const val IDLE_TICK_MS = 24 * 60 * 60 * 1000L

/** Starts and stops the BLE session apart from the service; the sensor screen calls it on takeover and release. */
internal interface StreamHost {
    fun resume()

    fun stop()
}

/**
 * The `:cgm-direct` BLE session as a long-lived job of the background service (ADR 0011 Section 6,
 * ADR 0009 Decision 2). It needs `connectedDevice`, so the service starts it only while
 * `BLUETOOTH_CONNECT` is granted. Without a stored sensor it asks for a day-long tick, so the 1-minute
 * tick of the session does not run (and poll the companion) for users who never took a sensor over.
 */
internal class Libre2StreamJob(
    private val stream: Libre2Stream,
    private val hasSensor: () -> Boolean,
) : BackgroundJob, StreamHost {
    private val lock = Any()
    private var serviceScope: CoroutineScope? = null
    private var streamScope: CoroutineScope? = null

    override val foregroundTypes: Set<ForegroundType> = setOf(ForegroundType.CONNECTED_DEVICE)

    override val maxTickIntervalMs: Long
        get() = if (hasSensor()) Libre2Stream.TICK_INTERVAL_MS else IDLE_TICK_MS

    override suspend fun onTick() = stream.onTick()

    override fun onStart(scope: CoroutineScope) {
        synchronized(lock) {
            serviceScope = scope
            launch(scope)
        }
    }

    override fun resume() {
        synchronized(lock) {
            streamScope?.cancel()
            serviceScope?.let { launch(it) }
        }
    }

    override fun stop() {
        synchronized(lock) {
            streamScope?.cancel()
            streamScope = null
        }
    }

    private fun launch(parent: CoroutineScope) {
        val context = parent.coroutineContext
        val child = CoroutineScope(context + SupervisorJob(context[Job]))
        streamScope = child
        stream.start(child)
    }
}

/** `BLUETOOTH_CONNECT` gates `connectedDevice` (ADR 0009 Decision 2); `specialUse` needs nothing. */
internal fun foregroundTypeAllowed(type: ForegroundType, bluetoothGranted: Boolean): Boolean =
    type != ForegroundType.CONNECTED_DEVICE || bluetoothGranted

/** The service helper's bounded wake lock as the stream's wake-lock port (spec 0008 item 17). */
internal class BoundedStreamWakeLock(private val lock: BoundedWakeLock) : StreamWakeLock {
    override suspend fun withLock(tag: String, timeoutMs: Long, block: suspend () -> Unit) =
        lock.withLock(tag, timeoutMs, block)
}
