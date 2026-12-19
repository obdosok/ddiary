package com.ddiary.cgmdirect

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Oop2BridgeTest {
    private val logger = RecordingLogger()
    private val channel = FakeChannel()
    private val signature = FakeSignature()
    private val pinStore = FakePinStore()
    private val log = testLog(logger)
    private val request = FramRequest(TAG_SERIAL, TAG_ID, PatchInfo(PATCH_BYTES), ByteArray(344), CAPTURE_MS, null)
    private val credentialsRequest = CredentialsRequest(TAG_SERIAL, TAG_ID, PatchInfo(PATCH_BYTES), 3)

    private fun bridge(timeoutMs: Long = 2_000) =
        Oop2Bridge(channel, Oop2Pin(signature, pinStore, log), log, PID, timeoutMs)

    private fun replyWith(vararg replies: String?) {
        channel.onSend = { _, deliver -> replies.forEach(deliver) }
    }

    private val goodReply get() = framReplyJson(syntheticImage())

    @Test
    fun aValidReplyIsDecoded() {
        replyWith(goodReply)
        val outcome = bridge().decodeFram(request)
        assertIs<Oop2Outcome.Ok<DecodedFram>>(outcome)
        assertEquals(emptyList(), logger.codes)
    }

    @Test
    fun theRequestIsAnExplicitBroadcastCarryingOurPidAndTheFramRegistration() {
        replyWith(goodReply)
        bridge().decodeFram(request)
        val (action, extras) = channel.sent.single()
        assertEquals("com.eveningoutpost.dexdrip.LIBRE_DATA", action)
        assertEquals(PID, extras["com.eveningoutpost.dexdrip.Extras.LIBRE_RAW_ID"])
    }

    @Test
    fun thePatchInfoGoesToOop2WithTheSeries303Substitution() {
        replyWith(goodReply)
        val patch = PatchInfo(byteArrayOf(0x84.toByte(), 0x0E, 0x30, 0x01, 0, 0))
        bridge().decodeFram(FramRequest(TAG_SERIAL, TAG_ID, patch, ByteArray(344), CAPTURE_MS, null))
        val sent = channel.sent.single().second[Oop2Wire.EXTRA_PATCH_INFO] as ByteArray
        assertEquals(0x7F, sent[0].toInt() and 0xFF)
    }

    @Test
    fun theReceiverExistsOnlyWhileTheRequestIsPending() {
        var during = -1
        channel.onSend = { _, deliver ->
            during = channel.activeListeners
            deliver(goodReply)
        }
        assertEquals(0, channel.activeListeners)
        bridge().decodeFram(request)
        assertEquals(1, during)
        assertEquals(0, channel.activeListeners)
    }

    @Test
    fun aWrongPidIsDroppedAndLoggedOnceThenTheGenuineReplyStillWins() {
        replyWith(framReplyJson(syntheticImage(), pid = PID + 1), goodReply)
        assertIs<Oop2Outcome.Ok<DecodedFram>>(bridge().decodeFram(request))
        assertEquals(listOf("cgm_direct.reply_wrong_pid"), logger.codes)
    }

    @Test
    fun everyContentRejectionIsLoggedOnceAsItsCodeAndNeverYieldsGlucose() {
        val badCrc = syntheticImage().also { it[100] = (it[100].toInt() xor 1).toByte() }
        val cases = mapOf(
            "cgm_direct.reply_wrong_length" to framReplyJson(ByteArray(300)),
            "cgm_direct.reply_bad_crc" to framReplyJson(badCrc),
            "cgm_direct.reply_sensor_time" to framReplyJson(syntheticImage(age = 30_000)),
            "cgm_direct.reply_implausible" to framReplyJson(syntheticImage(), trend = List(16) { 5.0 }),
            "cgm_direct.reply_malformed" to "not json",
        )
        for ((code, json) in cases) {
            logger.records.clear()
            replyWith(json)
            val outcome = bridge(timeoutMs = 80).decodeFram(request)
            assertIs<Oop2Outcome.Refused>(outcome, code)
            assertEquals(listOf(code, "cgm_direct.oop2_timeout"), logger.codes, code)
        }
    }

    @Test
    fun aMissingJsonExtraIsMalformed() {
        replyWith(null)
        assertEquals(Oop2Outcome.Refused(RefusalReason.Timeout), bridge(timeoutMs = 80).decodeFram(request))
        assertEquals(listOf("cgm_direct.reply_malformed", "cgm_direct.oop2_timeout"), logger.codes)
    }

    @Test
    fun aContentRejectionThatNeverGetsAGoodReplyEndsAsACorruptImage() {
        replyWith(framReplyJson(ByteArray(300)))
        assertEquals(Oop2Outcome.Refused(RefusalReason.CorruptImage), bridge(timeoutMs = 80).decodeFram(request))
    }

    @Test
    fun noReplyIsATimeoutLoggedOnce() {
        val started = System.nanoTime()
        assertEquals(Oop2Outcome.Refused(RefusalReason.Timeout), bridge(timeoutMs = 100).decodeFram(request))
        assertTrue(System.nanoTime() - started >= TimeUnit.MILLISECONDS.toNanos(100))
        assertEquals(listOf("cgm_direct.oop2_timeout"), logger.codes)
        assertEquals(0, channel.activeListeners)
    }

    @Test
    fun theDefaultTimeoutIsTwelveSeconds() {
        val bridge = Oop2Bridge(channel, Oop2Pin(signature, pinStore, log), log, PID)
        val field = Oop2Bridge::class.java.getDeclaredField("timeoutMs").apply { isAccessible = true }
        assertEquals(12_000L, field.get(bridge))
    }

    @Test
    fun aReplyAfterTheTimeoutIsDroppedAndLogged() {
        var late: ((String?) -> Unit)? = null
        channel.onSend = { _, deliver -> late = deliver }
        assertEquals(Oop2Outcome.Refused(RefusalReason.Timeout), bridge(timeoutMs = 50).decodeFram(request))
        logger.records.clear()
        late!!.invoke(goodReply)
        assertEquals(listOf("cgm_direct.reply_no_pending"), logger.codes)
        replyWith(goodReply)
        assertIs<Oop2Outcome.Ok<DecodedFram>>(bridge().decodeFram(request))
    }

    @Test
    fun anOop2ThatCannotDecodeIsRefusedWithoutWaiting() {
        replyWith("""{"ROW_ID":$PID}""")
        assertEquals(Oop2Outcome.Refused(RefusalReason.Oop2Refused), bridge().decodeFram(request))
        assertEquals(listOf("cgm_direct.oop2_declined"), logger.codes)
    }

    @Test
    fun aSecondRequestWhilePendingIsRefusedAndTheFirstStillCompletes() {
        val sent = CountDownLatch(1)
        var deliverFirst: ((String?) -> Unit)? = null
        channel.onSend = { _, deliver ->
            deliverFirst = deliver
            sent.countDown()
        }
        val bridge = bridge(timeoutMs = 5_000)
        val first = AtomicReference<Oop2Outcome<DecodedFram>>()
        val worker = thread { first.set(bridge.decodeFram(request)) }
        assertTrue(sent.await(3, TimeUnit.SECONDS))

        assertEquals(Oop2Outcome.Refused(RefusalReason.Busy), bridge.decodeFram(request))
        assertEquals(Oop2Outcome.Refused(RefusalReason.Busy), bridge.requestCredentials(credentialsRequest))
        assertEquals(1, channel.sent.size)

        deliverFirst!!.invoke(goodReply)
        worker.join(3_000)
        assertIs<Oop2Outcome.Ok<DecodedFram>>(first.get())
        assertEquals(listOf("cgm_direct.oop2_busy", "cgm_direct.oop2_busy"), logger.codes)
    }

    @Test
    fun anInterruptCleansUpAndPropagates() {
        val sent = CountDownLatch(1)
        channel.onSend = { _, _ -> sent.countDown() }
        val bridge = bridge(timeoutMs = 10_000)
        val thrown = AtomicReference<Throwable>()
        val worker = thread {
            try {
                bridge.decodeFram(request)
            } catch (e: InterruptedException) {
                thrown.set(e)
            }
        }
        assertTrue(sent.await(3, TimeUnit.SECONDS))
        worker.interrupt()
        worker.join(3_000)
        assertIs<InterruptedException>(thrown.get())
        assertEquals(0, channel.activeListeners)

        replyWith(goodReply)
        assertIs<Oop2Outcome.Ok<DecodedFram>>(bridge.decodeFram(request))
    }

    @Test
    fun aChangedSignatureStopsBeforeAnythingIsListenedToOrSent() {
        pinStore.value = "aa11"
        signature.digest = "bb22"
        assertEquals(Oop2Outcome.Refused(RefusalReason.Oop2SignatureChanged), bridge().decodeFram(request))
        assertEquals(0, channel.listenCount)
        assertEquals(emptyList(), channel.sent)
    }

    @Test
    fun notInstalledAndPinStorageFailureAreRefusedBeforeSending() {
        signature.digest = null
        assertEquals(Oop2Outcome.Refused(RefusalReason.Oop2Unavailable), bridge().decodeFram(request))
        signature.digest = "aa11"
        pinStore.failRead = true
        assertEquals(Oop2Outcome.Refused(RefusalReason.StorageFailed), bridge().decodeFram(request))
        assertEquals(emptyList(), channel.sent)
    }

    @Test
    fun credentialsAreRequestedForTheConnectionIndexAndDecoded() {
        replyWith(credentialsJson(following = listOf(byteArrayOf(4))))
        val ok = assertIs<Oop2Outcome.Ok<Oop2Credentials>>(bridge().requestCredentials(credentialsRequest))
        assertEquals(2, ok.value.loginBuffers.size)
        val (action, extras) = channel.sent.single()
        assertEquals("com.eveningoutpost.dexdrip.BLUETOOTH_ENABLE", action)
        assertEquals(3, extras[Oop2Wire.EXTRA_CONNECTION_INDEX])
        assertEquals(2000, extras[Oop2Wire.EXTRA_BUFFER_COUNT])
        assertEquals(42, extras[Oop2Wire.EXTRA_ENABLE_TIME])
        assertEquals("Oop2Credentials(redacted)", ok.value.toString())
    }

    @Test
    fun credentialRepliesAreCheckedForPidAndPayload() {
        replyWith("""{"ROW_ID":${PID + 1},"NfcUnlockBuffer":"AQ==","BtUnlockBuffer":"AQ=="}""")
        val outcome = bridge(timeoutMs = 80).requestCredentials(credentialsRequest)
        assertEquals(Oop2Outcome.Refused(RefusalReason.Timeout), outcome)
        assertEquals(listOf("cgm_direct.reply_wrong_pid", "cgm_direct.oop2_timeout"), logger.codes)

        replyWith("""{"ROW_ID":$PID,"NfcUnlockBuffer":"AQ==","BtUnlockBuffer":""}""")
        assertEquals(Oop2Outcome.Refused(RefusalReason.Oop2Refused), bridge().requestCredentials(credentialsRequest))
    }
}
