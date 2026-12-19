package com.ddiary.cgmdirect

import com.ddiary.common.Clock
import com.ddiary.common.Severity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.IOException

private const val CODE_NO_PERMISSION = "cgm_direct.stream_no_permission"
private const val CODE_NO_CREDENTIALS = "cgm_direct.stream_no_credentials"
private const val CODE_STORE_FAILED = "cgm_direct.stream_store_failed"
private const val CODE_SESSION_FAILED = "cgm_direct.stream_session_failed"

/**
 * The long-lived Libre 2 BLE session (spec 0008 item 17, ADR 0011 Section 6). The composition
 * root adapts it to the background service of ADR 0009: [start] on service start, [onTick] on the
 * [TICK_INTERVAL_MS] tick. It starts only with `BLUETOOTH_CONNECT` granted and stored transport
 * credentials; the tick starts it later when they arrive and runs timers that came due while the
 * process slept. Cancelling the service scope closes the link and releases the lock.
 */
class Libre2Stream(
    private val parts: StreamParts,
    private val clock: Clock,
    private val log: CgmLog,
    private val wakeLock: StreamWakeLock,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private var scope: CoroutineScope? = null
    private var run: Job? = null
    private var session: StreamSession? = null
    private var lastSkipCode: String? = null

    fun start(scope: CoroutineScope) {
        synchronized(this) {
            this.scope = scope
            tryStart()
        }
    }

    fun onTick() {
        synchronized(this) {
            tryStart()
            session?.nudge()
        }
    }

    private fun tryStart() {
        val scope = scope
        if (scope == null || run?.isActive == true) return
        val transport = loadTransport() ?: return
        lastSkipCode = null
        val next = StreamSession(parts, transport, StreamEnv(clock, log, wakeLock, workDispatcher))
        val handler = CoroutineExceptionHandler { _, error -> log.event(CODE_SESSION_FAILED, error = error) }
        session = next
        run = scope.launch(handler) { next.run() }
    }

    private fun loadTransport(): SensorTransport? =
        if (parts.hasBluetoothPermission()) loadStored() else skip(CODE_NO_PERMISSION)

    private fun loadStored(): SensorTransport? = try {
        parts.store.load() ?: skip(CODE_NO_CREDENTIALS)
    } catch (e: IOException) {
        log.event(CODE_STORE_FAILED, error = e)
        null
    }

    private fun skip(code: String): SensorTransport? {
        if (lastSkipCode != code) log.event(code, Severity.INFO)
        lastSkipCode = code
        return null
    }

    companion object {
        const val TICK_INTERVAL_MS = 60_000L
    }
}
