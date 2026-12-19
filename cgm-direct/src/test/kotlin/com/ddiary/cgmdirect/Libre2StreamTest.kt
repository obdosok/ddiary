package com.ddiary.cgmdirect

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Libre2StreamTest {
    private val logger = RecordingLogger()
    private val store = FakeTransportStore().apply { stored = testTransport() }
    private val channel = FakeChannel()
    private val sink = RecordingSink()
    private val links = mutableListOf<FakeGattLink>()
    private var permission = true
    private val wakeLock = FakeWakeLock()
    private val packet = ByteArray(46) { (it + 1).toByte() }

    private inner class Rig(scope: TestScope) {
        val clock = VirtualClock(scope.testScheduler)
        val log = CgmLog(logger, clock, SeqIds())
        val serviceScope = scope.backgroundScope.coroutineContext.let {
            CoroutineScope(it + SupervisorJob(it[Job]))
        }
        val bridge = Oop2Bridge(channel, Oop2Pin(FakeSignature(), FakePinStore(), log), log, PID, timeoutMs = 50)
        val parts = StreamParts(store, bridge, sink, { permission }) { _, events ->
            FakeGattLink(events).also { links += it }
        }
        val job = Libre2Stream(parts, clock, log, wakeLock, StandardTestDispatcher(scope.testScheduler))
        val link get() = links.last()
    }

    private fun wakeLockHeld(): Boolean = wakeLock.held

    private fun TestScope.started(): Rig = Rig(this).also {
        it.job.start(it.serviceScope)
        runCurrent()
    }

    private fun TestScope.streaming(rig: Rig) {
        rig.link.events(BleEvent.Connected)
        rig.link.events(BleEvent.ServicesDiscovered)
        runCurrent()
        rig.link.events(BleEvent.LoginWritten(true))
        rig.link.events(BleEvent.NotificationsEnabled(true))
        runCurrent()
    }

    @Test
    fun theTickIntervalIsOneMinute() {
        assertEquals(60_000L, Libre2Stream.TICK_INTERVAL_MS)
    }

    @Test
    fun withoutBluetoothConnectTheJobDoesNotStartUntilItIsGranted() = runTest {
        permission = false
        val rig = started()
        assertTrue(links.isEmpty())
        assertEquals(listOf("cgm_direct.stream_no_permission"), logger.codes)
        rig.job.onTick()
        runCurrent()
        assertEquals(listOf("cgm_direct.stream_no_permission"), logger.codes)
        permission = true
        rig.job.onTick()
        runCurrent()
        assertEquals(1, links.size)
        rig.serviceScope.cancel()
    }

    @Test
    fun withoutStoredCredentialsTheJobDoesNotStart() = runTest {
        store.stored = null
        val rig = started()
        assertTrue(links.isEmpty())
        assertEquals(listOf("cgm_direct.stream_no_credentials"), logger.codes)
        rig.serviceScope.cancel()
    }

    @Test
    fun anUnreadableStoreDoesNotStartTheJobAndIsLoggedWithoutItsMessage() = runTest {
        store.failLoad = true
        val rig = started()
        assertTrue(links.isEmpty())
        assertEquals(listOf("cgm_direct.stream_store_failed"), logger.codes)
        rig.serviceScope.cancel()
    }

    @Test
    fun startingConnectsDirectPublishesConnectingAndHoldsTheBoundedWakeLock() = runTest {
        val rig = started()
        assertEquals(listOf("direct"), rig.link.commands)
        assertEquals(
            listOf(DirectCgmEvent.LinkState(TAG_SERIAL, LinkStatus.Connecting, null)),
            sink.all<DirectCgmEvent.LinkState>(),
        )
        assertTrue(wakeLockHeld())
        rig.serviceScope.cancel()
    }

    @Test
    fun theLoginIsWrittenInTheDiscoveryCallbackAndNotificationsFollowTheLoginWrite() = runTest {
        val rig = started()
        rig.link.events(BleEvent.Connected)
        runCurrent()
        assertEquals(listOf("direct"), rig.link.commands)
        assertContentEquals(testTransport().loginFor(5), rig.link.armed)
        rig.link.events(BleEvent.ServicesDiscovered)
        runCurrent()
        assertEquals(listOf("direct", "login"), rig.link.commands)
        assertContentEquals(testTransport().loginFor(5), rig.link.login)
        rig.link.events(BleEvent.LoginWritten(true))
        runCurrent()
        assertEquals(listOf("direct", "login", "notify"), rig.link.commands)
        rig.serviceScope.cancel()
    }

    @Test
    fun aPacketIsDecodedAndEmittedOnceEvenWhenTheSensorRepeatsIt() = runTest {
        channel.onSend = { _, deliver -> deliver(bleReplyJson(trend = listOf(123.456))) }
        val rig = started()
        streaming(rig)
        rig.link.sendPacket(packet)
        runCurrent()
        advanceTimeBy(4_000)
        rig.link.sendPacket(packet)
        runCurrent()
        val readings = sink.all<DirectCgmEvent.MinuteReading>()
        assertEquals(1, readings.size)
        assertEquals(700, readings.single().sensorMinute)
        assertEquals(123.456, readings.single().factoryMgDl)
        assertEquals(1, channel.sent.size)
        assertEquals(6, store.stored!!.connectionIndex)
        assertEquals(LinkStatus.Streaming, sink.all<DirectCgmEvent.LinkState>().last().status)
        assertFalse(wakeLockHeld())
        rig.serviceScope.cancel()
    }

    @Test
    fun aRefusedDecodeIsReportedOnceUntilTheNextSuccess() = runTest {
        channel.onSend = { _, deliver -> deliver(bleReplyJson(trend = listOf(5000.0))) }
        val rig = started()
        streaming(rig)
        rig.link.sendPacket(packet)
        runCurrent()
        rig.link.sendPacket(ByteArray(46) { (it + 9).toByte() })
        runCurrent()
        assertEquals(listOf(DirectCgmEvent.Refused(RefusalReason.CorruptImage)), sink.all<DirectCgmEvent.Refused>())
        assertTrue(sink.all<DirectCgmEvent.MinuteReading>().isEmpty())
        rig.serviceScope.cancel()
    }

    @Test
    fun withoutAnAnchorNoPacketIsSentToOop2AndTheCodeIsLoggedOnce() = runTest {
        store.stored = testTransport(anchor = null)
        val rig = started()
        streaming(rig)
        rig.link.sendPacket(packet)
        runCurrent()
        rig.link.sendPacket(ByteArray(46) { (it + 9).toByte() })
        runCurrent()
        assertTrue(channel.sent.isEmpty())
        assertTrue(sink.all<DirectCgmEvent.MinuteReading>().isEmpty())
        assertEquals(1, logger.codes.count { it == "cgm_direct.stream_no_anchor" })
        rig.serviceScope.cancel()
    }

    @Test
    fun theWatchdogReconnectsAfterSilenceThenBacksOff() = runTest {
        val rig = started()
        rig.link.events(BleEvent.Connected)
        runCurrent()
        advanceTimeBy(61_000)
        assertTrue("disconnect" in rig.link.commands, "silent link is asked to disconnect")
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals("close", rig.link.commands.last())
        advanceTimeBy(15_000)
        runCurrent()
        assertEquals("direct", rig.link.commands.last())
        assertEquals(2, rig.link.commands.count { it == "direct" })
        rig.serviceScope.cancel()
    }

    @Test
    fun theTickRunsTimersThatCameDueWhileTheProcessSlept() = runTest {
        val rig = started()
        rig.clock.skewMs = 200_000
        rig.job.onTick()
        runCurrent()
        assertEquals(listOf("direct", "close", "auto"), rig.link.commands)
        rig.serviceScope.cancel()
    }

    @Test
    fun cancellingTheServiceScopeClosesTheLinkAndReleasesTheLock() = runTest {
        val rig = started()
        rig.link.events(BleEvent.Connected)
        runCurrent()
        assertTrue(wakeLockHeld())
        rig.serviceScope.cancel()
        runCurrent()
        assertEquals("close", rig.link.commands.last())
        assertFalse(wakeLockHeld())
    }

    @Test
    fun aFailedSessionIsLoggedAndTheNextTickStartsANewOne() = runTest {
        sink.failOnce = IllegalStateException("boom")
        val rig = started()
        assertEquals(listOf("cgm_direct.stream_session_failed"), logger.codes)
        assertEquals("close", rig.link.commands.last())
        rig.job.onTick()
        runCurrent()
        assertEquals(2, links.size)
        assertEquals(listOf("direct"), rig.link.commands)
        rig.serviceScope.cancel()
    }

    @Test
    fun theUnlockBuffersAreRefreshedFromOop2BeforeTheyRunOut() = runTest {
        store.stored = testTransport(index = 5, base = 0, buffers = List(50) { byteArrayOf(it.toByte()) })
        channel.onSend = { _, deliver -> deliver(credentialsJson(following = listOf(byteArrayOf(5), byteArrayOf(6)))) }
        val rig = started()
        val (action, extras) = channel.sent.single()
        assertEquals("com.eveningoutpost.dexdrip.BLUETOOTH_ENABLE", action)
        assertEquals(5, extras[Oop2Wire.EXTRA_CONNECTION_INDEX])
        assertEquals(5, store.stored!!.unlockBaseIndex)
        assertEquals(3, store.stored!!.unlockBuffers.size)
        assertEquals(listOf("direct"), rig.link.commands)
        rig.serviceScope.cancel()
    }

    @Test
    fun withNoIndexLeftTheJobWaitsForTheRefreshedLimitThenConnects() = runTest {
        store.stored = testTransport(index = 5, base = 0, buffers = List(5) { byteArrayOf(it.toByte()) })
        val rig = started()
        assertEquals(emptyList(), rig.link.commands)
        assertEquals(LinkStatus.Waiting, sink.all<DirectCgmEvent.LinkState>().single().status)
        assertEquals("cgm_direct.stream_refresh_failed", logger.codes.last { it.startsWith("cgm_direct.stream") })
        channel.onSend = { _, deliver -> deliver(credentialsJson()) }
        advanceTimeBy(61_000)
        runCurrent()
        assertEquals(listOf("direct"), rig.link.commands)
        rig.serviceScope.cancel()
    }
}
