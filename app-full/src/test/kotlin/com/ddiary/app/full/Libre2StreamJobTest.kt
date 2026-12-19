package com.ddiary.app.full

import com.ddiary.cgmdirect.BleEvent
import com.ddiary.cgmdirect.GattLink
import com.ddiary.cgmdirect.Libre2Stream
import com.ddiary.cgmdirect.Oop2Bridge
import com.ddiary.cgmdirect.Oop2Pin
import com.ddiary.cgmdirect.StreamParts
import com.ddiary.cgmdirect.StreamWakeLock
import com.ddiary.platform.background.ForegroundType
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class Libre2StreamJobTest {
    private class RecordingLink : GattLink {
        val commands = CopyOnWriteArrayList<String>()

        override fun connect(autoConnect: Boolean) {
            commands += "connect"
        }

        override fun writeLogin(buffer: ByteArray) = Unit

        override fun enableNotifications() = Unit

        override fun disconnect() {
            commands += "disconnect"
        }

        override fun close() {
            commands += "close"
        }
    }

    private val clock = CgmTestClock()
    private val log = cgmLog(clock)
    private val store = FakeTransportStore(testTransport())
    private val links = CopyOnWriteArrayList<RecordingLink>()
    private var permission = true
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val stream = Libre2Stream(
        parts = StreamParts(
            store = store,
            bridge = Oop2Bridge(FakeOop2Channel(), Oop2Pin(FakeOop2Signature(), FakeOop2PinStore(), log), log, 1),
            sink = { },
            hasBluetoothPermission = { permission },
            linkFactory = { _: ByteArray, _: (BleEvent) -> Unit -> RecordingLink().also { links += it } },
        ),
        clock = clock,
        log = log,
        wakeLock = object : StreamWakeLock {
            override suspend fun withLock(tag: String, timeoutMs: Long, block: suspend () -> Unit) = block()
        },
    )
    private val job = Libre2StreamJob(stream) { store.stored != null }

    private fun awaitLinks(count: Int) = runBlocking {
        withTimeout(5_000) { while (links.size < count) delay(5) }
    }

    private fun awaitCommand(link: RecordingLink, command: String) = runBlocking {
        withTimeout(5_000) { while (command !in link.commands) delay(5) }
    }

    /** The session is running once its first link connected; cancelling earlier would only drop a link never used. */
    private fun awaitRunning(index: Int = 0) {
        awaitLinks(index + 1)
        awaitCommand(links[index], "connect")
    }

    @Test
    fun theJobNeedsTheConnectedDeviceForegroundType() {
        assertEquals(setOf(ForegroundType.CONNECTED_DEVICE), job.foregroundTypes)
    }

    @Test
    fun startingTheJobOpensTheLinkOfTheStoredSensor() {
        job.onStart(serviceScope)

        awaitRunning()
        serviceScope.cancel()
    }

    @Test
    fun withoutTheBluetoothPermissionNothingStartsUntilItIsGrantedAndATickComes() {
        permission = false
        job.onStart(serviceScope)
        runBlocking { job.onTick() }

        assertTrue(links.isEmpty())

        permission = true
        runBlocking { job.onTick() }
        awaitRunning()
        serviceScope.cancel()
    }

    @Test
    fun stoppingTheJobClosesTheLinkAndATickDoesNotRestartIt() {
        job.onStart(serviceScope)
        awaitRunning()
        val link = links.single()

        job.stop()
        awaitCommand(link, "close")
        store.stored = null
        runBlocking { job.onTick() }

        assertEquals(1, links.size)
        serviceScope.cancel()
    }

    @Test
    fun resumingAfterAStopStartsANewSession() {
        job.onStart(serviceScope)
        awaitRunning()
        job.stop()
        awaitCommand(links.single(), "close")

        job.resume()

        awaitRunning(1)
        serviceScope.cancel()
    }

    @Test
    fun cancellingTheServiceScopeStopsTheSession() {
        job.onStart(serviceScope)
        awaitRunning()

        serviceScope.cancel()

        awaitCommand(links.single(), "close")
    }

    @Test
    fun theTickIsAMinuteWithASensorAndADayWithout() {
        assertEquals(Libre2Stream.TICK_INTERVAL_MS, job.maxTickIntervalMs)

        store.stored = null

        assertEquals(24 * 60 * 60 * 1000L, job.maxTickIntervalMs)
    }

    @Test
    fun connectedDeviceIsAllowedOnlyWithTheBluetoothPermission() {
        assertFalse(foregroundTypeAllowed(ForegroundType.CONNECTED_DEVICE, bluetoothGranted = false))
        assertTrue(foregroundTypeAllowed(ForegroundType.CONNECTED_DEVICE, bluetoothGranted = true))
        assertTrue(foregroundTypeAllowed(ForegroundType.SPECIAL_USE, bluetoothGranted = false))
    }
}
