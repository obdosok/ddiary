package com.ddiary.platform.watch

import com.ddiary.common.Severity
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * Runs the loopback server while a port is configured (ADR 0009 Decision 1): a busy port is retried
 * every [retryIntervalMs] and never taken over; [state] drives the Settings state line.
 */
class WatchServerHost(
    dependencies: WatchServerDependencies,
    private val retryIntervalMs: Long = RETRY_INTERVAL_MS,
) {
    private val log = WatchLog(dependencies.logger, dependencies.clock, dependencies.idGenerator)
    private val server = WatchServer(
        WatchInfoHandler(
            dependencies.readings,
            dependencies.clock,
            dependencies.batteryPercent,
            dependencies.extension,
            dependencies.treatment,
        ),
        log,
    )
    private val mutableState = MutableStateFlow<WatchServerState>(WatchServerState.Off)

    val state: StateFlow<WatchServerState> = mutableState.asStateFlow()

    /** Follows [port]: a port serves, `null` stops. Never returns; cancel it to stop the server. */
    suspend fun run(port: Flow<Int?>) {
        try {
            port.collectLatest { configured ->
                if (configured == null) mutableState.value = WatchServerState.Off else serveOn(configured)
            }
        } finally {
            mutableState.value = WatchServerState.Off
        }
    }

    private suspend fun serveOn(port: Int) {
        var reportedBusy = false
        while (true) {
            val binding = try {
                LoopbackBinding.bind(port)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                if (!reportedBusy) log.event(Severity.WARN, WatchLog.BIND_FAILED, e)
                reportedBusy = true
                mutableState.value = WatchServerState.Busy(port)
                delay(retryIntervalMs)
                continue
            }
            binding.ipv6Error?.let { log.event(Severity.INFO, WatchLog.IPV6_UNAVAILABLE, it) }
            mutableState.value = WatchServerState.Listening(binding.port)
            server.serve(binding)
        }
    }

    companion object {
        const val RETRY_INTERVAL_MS = 60_000L
    }
}
