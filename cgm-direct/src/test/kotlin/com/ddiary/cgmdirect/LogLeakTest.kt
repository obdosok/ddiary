package com.ddiary.cgmdirect

import com.ddiary.platform.background.BoundedWakeLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.content.Context
import org.robolectric.RuntimeEnvironment
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LogLeakTest {
    private val unlock = byteArrayOf(0x5A, 0x6B, 0x7C, 0x1D)
    private val login = byteArrayOf(0x4E, 0x3F, 0x2A, 0x19)
    private val mac = byteArrayOf(0x61, 0x52, 0x43, 0x34, 0x25, 0x16)

    @Test
    fun noLogLineCarriesUnlockDataMacSerialOrGlucose() {
        val logger = RecordingLogger()
        val clock = FixedClock()
        val log = CgmLog(logger, clock, SeqIds())
        val channel = FakeChannel()
        val store = FakeTransportStore()
        val signature = FakeSignature("ee99")
        val pinStore = FakePinStore("cc77")
        val reader = Libre2Reader(
            Oop2Bridge(channel, Oop2Pin(signature, pinStore, log), log, PID, timeoutMs = 60),
            store,
            clock,
            log,
        )
        val serial = TAG_SERIAL.value
        val creds = credentialsJson(unlock = unlock, login = login, following = emptyList())
        val badImage = syntheticImage().also { it[100] = (it[100].toInt() xor 1).toByte() }
        val glucose = listOf(123.456789) + List(15) { 100.5 }

        pinStore.value = "ee99"
        val reversedMac = mac.reversedArray()
        val failing = FakeTag(macReply = byteArrayOf(0) + reversedMac).apply {
            failMessage = "lost $serial ${mac.hex()}"
        }
        val scenarios = listOf<() -> Unit>(
            {
                channel.onSend = { _, d -> d(creds) }
                store.failSave = true
                reader.enableStreaming(FakeTag(macReply = byteArrayOf(0) + reversedMac))
            },
            {
                channel.onSend = { _, d -> d(framReplyJson(badImage, trend = glucose)) }
                reader.read(FakeTag())
            },
            {
                channel.onSend = { _, d -> d(framReplyJson(syntheticImage(), pid = 1, trend = glucose)) }
                reader.read(FakeTag())
            },
            { failing.failOn = { true }; reader.read(failing) },
            { failing.failOn = { true }; reader.enableStreaming(failing) },
            { pinStore.value = "cc77"; channel.onSend = { _, d -> d(creds) }; reader.read(FakeTag()) },
            { pinStore.value = "ee99"; pinStore.failRead = true; reader.read(FakeTag()) },
        )
        scenarios.forEach { it() }

        val text = logger.text()
        assertTrue(logger.records.size >= scenarios.size - 1, "scenarios must have logged something")
        val secrets = listOf(
            serial, mac.hex(), reversedMac.hex(), unlock.hex(), login.hex(),
            b64(unlock), b64(login), "123.456789", "cc77", "ee99", "tag lost",
        )
        for (secret in secrets) {
            assertFalse(secret.lowercase() in text.lowercase(), "log leaks a secret")
        }
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    @Test
    fun noStreamJobLogLineCarriesPacketsMacSerialOrGlucose() = runTest {
        val logger = RecordingLogger()
        val clock = VirtualClock(testScheduler)
        val log = CgmLog(logger, clock, SeqIds())
        val channel = FakeChannel()
        val store = FakeTransportStore()
        val packet = ByteArray(46) { (0x60 + it).toByte() }
        val links = mutableListOf<FakeGattLink>()
        val bridge = Oop2Bridge(channel, Oop2Pin(FakeSignature(), FakePinStore(), log), log, PID, timeoutMs = 50)
        val sink = RecordingSink()
        val parts = StreamParts(store, bridge, BLE_FIELDS, sink, { true }) { _, events ->
            FakeGattLink(events).also { links += it }
        }
        val scope = backgroundScope.coroutineContext.let { CoroutineScope(it + SupervisorJob(it[Job])) }
        val job = Libre2StreamJob(
            parts, clock, log, BoundedWakeLock(RuntimeEnvironment.getApplication()),
            StandardTestDispatcher(testScheduler),
        )

        store.stored = testTransport(index = 5, base = 0, buffers = List(3) { login })
        store.failSave = true
        val credentials = credentialsJson(unlock = unlock, login = login, following = emptyList())
        channel.onSend = { _, deliver -> deliver(credentials) }
        job.onStart(scope)
        runCurrent()
        channel.onSend = { _, deliver -> deliver(bleReplyJson(glucose = 5000.123456, minute = 700)) }
        links.last().events(BleEvent.Connected)
        links.last().events(BleEvent.ServicesDiscovered)
        links.last().events(BleEvent.LoginWritten(true))
        links.last().events(BleEvent.NotificationsEnabled(true))
        runCurrent()
        links.last().sendPacket(packet)
        runCurrent()
        advanceTimeBy(200_000)
        store.failLoad = true
        scope.cancel()
        runCurrent()
        store.failLoad = true
        Libre2StreamJob(parts, clock, log, BoundedWakeLock(RuntimeEnvironment.getApplication())).also {
            it.onStart(CoroutineScope(SupervisorJob()))
        }

        val text = logger.text().lowercase()
        assertTrue(logger.records.isNotEmpty(), "scenario must have logged something")
        val secrets = listOf(
            TAG_SERIAL.value, mac.hex(), mac.reversedArray().hex(), packet.hex(), b64(packet), "5000.123456",
            unlock.hex(), login.hex(), b64(unlock), b64(login),
        )
        for (secret in secrets) {
            assertFalse(secret.lowercase() in text, "stream job log leaks a secret")
        }
    }
}
