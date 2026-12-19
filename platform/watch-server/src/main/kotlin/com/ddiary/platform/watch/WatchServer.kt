package com.ddiary.platform.watch

import com.ddiary.common.Severity
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal const val SOCKET_TIMEOUT_MS = 5_000
internal const val MAX_CONNECTIONS = 4
private const val ACCEPT_RETRY_MS = 1_000L

/** Serves [handler] on already-bound loopback sockets until cancelled; bounded in connections and time. */
internal class WatchServer(
    private val handler: WatchInfoHandler,
    private val log: WatchLog,
) {
    private val open = AtomicInteger(0)
    private val clients = ConcurrentHashMap.newKeySet<Socket>()

    @Volatile
    private var stopping = false

    suspend fun serve(binding: LoopbackBinding): Nothing = coroutineScope {
        stopping = false
        binding.sockets.forEach { socket -> launch(Dispatchers.IO) { acceptLoop(socket) } }
        try {
            awaitCancellation()
        } finally {
            stopping = true
            binding.close()
            clients.forEach { it.close() }
        }
    }

    private suspend fun CoroutineScope.acceptLoop(server: ServerSocket) {
        while (isActive && !server.isClosed) {
            val client = try {
                server.accept()
            } catch (e: IOException) {
                if (server.isClosed) return
                log.event(Severity.ERROR, WatchLog.ACCEPT_FAILED, e)
                delay(ACCEPT_RETRY_MS)
                continue
            }
            if (open.incrementAndGet() > MAX_CONNECTIONS) {
                open.decrementAndGet()
                log.rejected(STATUS_BUSY)
                refuse(client)
            } else {
                clients += client
                launch(Dispatchers.IO) { serveClient(client) }
            }
        }
    }

    private fun refuse(client: Socket) {
        try {
            client.use { writeResponse(it.getOutputStream(), WatchResponse(STATUS_BUSY, "Busy")) }
        } catch (e: IOException) {
            log.event(Severity.WARN, WatchLog.REQUEST_FAILED, e)
        }
    }

    private suspend fun serveClient(client: Socket) {
        try {
            runCatching { client.use { respond(it) } }.onFailure { logFailure(it) }
        } finally {
            clients -= client
            open.decrementAndGet()
        }
    }

    private suspend fun respond(socket: Socket) {
        socket.soTimeout = SOCKET_TIMEOUT_MS
        val response = when (val request = readRequest(socket.getInputStream())) {
            WatchRequest.Empty -> return
            is WatchRequest.Rejected -> WatchResponse(request.status, "Rejected")
            is WatchRequest.Parsed -> handler.handle(request)
        }
        if (response.status != STATUS_OK) log.rejected(response.status)
        writeResponse(socket.getOutputStream(), response)
    }

    /** Cancellation and fatal errors keep propagating; sockets closed by shutdown are not failures. */
    private fun logFailure(failure: Throwable) {
        when {
            failure is CancellationException || failure is Error -> throw failure
            failure is SocketTimeoutException -> log.event(Severity.WARN, WatchLog.REQUEST_FAILED)
            failure is SocketException && stopping -> Unit
            else -> log.event(Severity.ERROR, WatchLog.REQUEST_FAILED, failure)
        }
    }
}
