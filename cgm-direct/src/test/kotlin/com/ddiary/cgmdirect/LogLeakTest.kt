package com.ddiary.cgmdirect

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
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
}
