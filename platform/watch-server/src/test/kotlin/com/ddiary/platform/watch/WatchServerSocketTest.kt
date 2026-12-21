package com.ddiary.platform.watch

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class WatchServerSocketTest {
    private val logger = RecordingLogger()
    private val readings = FakeReadings(listOf(reading(120.0, NOW - 1000)))
    private val port = MutableStateFlow<Int?>(null)
    private val host = WatchServerHost(dependencies(readings, logger), retryIntervalMs = 50)

    private fun freePort(): Int = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }

    private fun request(port: Int, raw: String, host: String = "127.0.0.1"): String =
        Socket(host, port).use { socket ->
            socket.soTimeout = 10_000
            socket.getOutputStream().write(raw.toByteArray())
            socket.getOutputStream().flush()
            socket.getInputStream().readBytes().decodeToString()
        }

    private fun withServer(block: suspend (Int) -> Unit) = runBlocking {
        val job: Job = CoroutineScope(Dispatchers.IO).launch { host.run(port) }
        try {
            block(0)
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun listeningPort(): Int =
        withTimeout(10_000) {
            (host.state.first { it is WatchServerState.Listening } as WatchServerState.Listening).port
        }

    @Test
    fun bindsLoopbackOnlyAndNeverAWildcardOrLanAddress() {
        LoopbackBinding.bind(0).use { binding ->
            assertTrue(binding.sockets.isNotEmpty())
            binding.sockets.forEach {
                assertTrue(it.inetAddress.isLoopbackAddress, "${it.inetAddress}")
                assertFalse(it.inetAddress.isAnyLocalAddress)
            }
            assertTrue(binding.sockets.any { it.inetAddress.hostAddress == "127.0.0.1" })
            val lan = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is java.net.Inet4Address && !it.isLoopbackAddress }
            if (lan != null) {
                assertFailsWith<java.io.IOException> {
                    Socket().use { it.connect(InetSocketAddress(lan, binding.port), 2_000) }
                }
            }
        }
    }

    @Test
    fun servesInfoJsonOverALoopbackSocket() = withServer {
        port.value = freePort()
        val served = listeningPort()
        val reply = request(served, "GET /info.json HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")
        assertTrue(reply.startsWith("HTTP/1.1 200 OK\r\n"), reply)
        assertTrue("Content-Type: text/plain" in reply)
        assertTrue("Connection: close" in reply)
        assertTrue("\"bg\":{\"val\":\"120\"" in reply)
    }

    @Test
    fun answersRefusalsOverTheSocket() = withServer {
        port.value = freePort()
        val served = listeningPort()
        fun status(raw: String) = request(served, raw).lineSequence().first().trim()
        assertEquals("HTTP/1.1 404 Not Found", status("GET /nope HTTP/1.1\r\n\r\n"))
        assertEquals("HTTP/1.1 405 Method Not Allowed", status("POST /info.json HTTP/1.1\r\n\r\n"))
        assertEquals(
            "HTTP/1.1 431 Request Header Fields Too Large",
            status("GET /${"a".repeat(MAX_LINE_BYTES)} HTTP/1.1\r\n\r\n"),
        )
        assertEquals(
            "HTTP/1.1 431 Request Header Fields Too Large",
            status("GET /info.json HTTP/1.1\r\n" + "X: 1\r\n".repeat(MAX_HEADER_LINES + 1) + "\r\n"),
        )
    }

    @Test
    fun longPollOverTheSocketReturnsOnANewReading() = withServer {
        port.value = freePort()
        val served = listeningPort()
        val reply = CoroutineScope(Dispatchers.IO).launch {
            readings.all.value = readings.all.value + reading(150.0, NOW + 1)
        }
        val body = request(served, "GET /info.json?newer_than=$NOW&wait=30 HTTP/1.1\r\n\r\n")
        reply.join()
        assertTrue("\"val\":\"150\"" in body, body)
    }

    @Test
    fun capsOpenConnections() = withServer {
        port.value = freePort()
        val served = listeningPort()
        val idle = List(MAX_CONNECTIONS) { Socket("127.0.0.1", served) }
        try {
            // Wait for the cap rather than sampling one moment: the server still has to accept
            // the idle sockets, which takes longer than any fixed sleep under a parallel build.
            var reply = ""
            withTimeout(10_000) {
                while (!reply.startsWith("HTTP/1.1 503")) {
                    delay(50)
                    reply = request(served, "GET /info.json HTTP/1.1\r\n\r\n")
                }
            }
            assertTrue(reply.startsWith("HTTP/1.1 503"), reply)
        } finally {
            idle.forEach { it.close() }
        }
    }

    @Test
    fun busyPortReportsBusyThenListensAfterTheHolderReleases() {
        val holder = ServerSocket(0, 1, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
        val busyPort = holder.localPort
        withServer {
            port.value = busyPort
            withTimeout(10_000) { host.state.first { it == WatchServerState.Busy(busyPort) } }
            holder.close()
            withTimeout(10_000) { host.state.first { it == WatchServerState.Listening(busyPort) } }
        }
        assertEquals(1, logger.codes().count { it == "watch.bind_failed" })
    }

    @Test
    fun clearingThePortStopsTheServerAndFreesIt() = withServer {
        val chosen = freePort()
        port.value = chosen
        listeningPort()
        port.value = null
        withTimeout(10_000) { host.state.first { it == WatchServerState.Off } }
        ServerSocket(chosen, 1, InetAddress.getLoopbackAddress()).close()
    }

    @Test
    fun logsCarryCodesOnlyNeverAValueOrAQuery() = withServer {
        port.value = freePort()
        val served = listeningPort()
        request(served, "GET /secret?token=abc123&graph=1 HTTP/1.1\r\n\r\n")
        request(served, "GET /info.json HTTP/1.1\r\n\r\n")
        val text = logger.records.joinToString { it.toString() }
        assertTrue("watch.rejected_404" in logger.codes())
        assertFalse("abc123" in text || "secret" in text || "120" in text)
    }
}
