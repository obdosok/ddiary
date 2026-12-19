package com.ddiary.cgmdirect

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Oop2BleDecodeTest {
    private val logger = RecordingLogger()
    private val channel = FakeChannel()
    private val log = testLog(logger)
    private val packet = ByteArray(46) { it.toByte() }

    private fun bridge(timeoutMs: Long = 2_000) =
        Oop2Bridge(channel, Oop2Pin(FakeSignature(), FakePinStore(), log), log, PID, timeoutMs)

    private fun request(previous: LastScan? = null, captureMs: Long = CAPTURE_MS) =
        BleDecodeRequest(TAG_SERIAL, TAG_ID, packet, captureMs, TEST_ANCHOR, previous)

    private fun replyWith(vararg replies: String?) {
        channel.onSend = { _, deliver -> replies.forEach(deliver) }
    }

    @Test
    fun aValidReplyIsOneMinuteReadingFromTheNewestTrendValueStampedWithTheCaptureTime() {
        replyWith(bleReplyJson(trend = listOf(123.456, 110.0)))
        val outcome = bridge().decodeBle(request())
        val reading = assertIs<Oop2Outcome.Ok<DirectCgmEvent.MinuteReading>>(outcome).value
        assertEquals(DirectCgmEvent.MinuteReading(TAG_SERIAL, 700, CAPTURE_MS, 123.456), reading)
        assertEquals(emptyList(), logger.codes)
    }

    @Test
    fun theSensorMinuteIsTheAnchorAgePlusTheElapsedMinutesRoundedToTheMinute() {
        replyWith(bleReplyJson())
        val at = CAPTURE_MS + 3 * 60_000 + 29_000
        val reading = assertIs<Oop2Outcome.Ok<DirectCgmEvent.MinuteReading>>(
            bridge().decodeBle(request(captureMs = at)),
        )
        assertEquals(703, reading.value.sensorMinute)
        val later = CAPTURE_MS + 3 * 60_000 + 30_000
        val rounded = assertIs<Oop2Outcome.Ok<DirectCgmEvent.MinuteReading>>(
            bridge().decodeBle(request(captureMs = later)),
        )
        assertEquals(704, rounded.value.sensorMinute)
    }

    @Test
    fun anEchoedTimestampEqualToTheRequestIsAccepted() {
        replyWith(bleReplyJson(timestamp = CAPTURE_MS))
        assertIs<Oop2Outcome.Ok<*>>(bridge().decodeBle(request()))
    }

    @Test
    fun anEchoedTimestampThatDiffersIsDroppedAndTheGenuineReplyStillWins() {
        replyWith(bleReplyJson(timestamp = CAPTURE_MS + 1), bleReplyJson(timestamp = CAPTURE_MS))
        assertIs<Oop2Outcome.Ok<*>>(bridge().decodeBle(request()))
        assertEquals(listOf("cgm_direct.reply_timestamp"), logger.codes)
    }

    @Test
    fun theRequestCarriesThePacketTheCaptureTimeTheUidAndOurPid() {
        replyWith(bleReplyJson())
        bridge().decodeBle(request())
        val (action, extras) = channel.sent.single()
        assertEquals("com.eveningoutpost.dexdrip.LIBRE_BLE_DATA", action)
        assertContentEquals(packet, extras[Oop2Wire.EXTRA_DATA_BUFFER] as ByteArray)
        assertEquals(CAPTURE_MS, extras[Oop2Wire.EXTRA_TIMESTAMP])
        assertContentEquals(TAG_ID, extras[Oop2Wire.EXTRA_PATCH_UID] as ByteArray)
        assertEquals(PID, extras[Oop2Wire.EXTRA_PROCESS_ID])
    }

    @Test
    fun theReceiverListensForTheBleResultActionOnlyWhilePending() {
        var during = -1
        channel.onSend = { _, deliver ->
            during = channel.activeListeners
            deliver(bleReplyJson())
        }
        bridge().decodeBle(request())
        assertEquals(1, during)
        assertEquals(0, channel.activeListeners)
    }

    @Test
    fun aWrongPidIsDroppedOnceAndTheGenuineReplyStillWins() {
        replyWith(bleReplyJson(pid = PID + 1), bleReplyJson())
        assertIs<Oop2Outcome.Ok<*>>(bridge().decodeBle(request()))
        assertEquals(listOf("cgm_direct.reply_wrong_pid"), logger.codes)
    }

    @Test
    fun anImplausibleValueIsDroppedAndTheRequestTimesOutAsCorrupt() {
        replyWith(bleReplyJson(trend = listOf(5000.0)))
        val outcome = bridge(timeoutMs = 50).decodeBle(request())
        assertEquals(Oop2Outcome.Refused(RefusalReason.CorruptImage), outcome)
        assertEquals(listOf("cgm_direct.reply_implausible", "cgm_direct.oop2_timeout"), logger.codes)
    }

    @Test
    fun aDerivedMinuteBehindThePreviousAcceptedMinuteIsRejected() {
        replyWith(bleReplyJson())
        val previous = LastScan(ageMinutes = 705, captureTimeUtcMs = CAPTURE_MS - 60_000)
        val outcome = bridge(timeoutMs = 50).decodeBle(request(previous))
        assertEquals(Oop2Outcome.Refused(RefusalReason.CorruptImage), outcome)
        assertEquals("cgm_direct.reply_sensor_time", logger.codes.first())
    }

    @Test
    fun aDerivedMinuteFasterThanRealTimePlusSlackIsRejected() {
        replyWith(bleReplyJson())
        val previous = LastScan(ageMinutes = 690, captureTimeUtcMs = CAPTURE_MS - 60_000)
        bridge(timeoutMs = 50).decodeBle(request(previous))
        assertEquals("cgm_direct.reply_sensor_time", logger.codes.first())
    }

    @Test
    fun aDerivedMinuteWithinRealTimePacePlusSlackIsAccepted() {
        replyWith(bleReplyJson())
        val previous = LastScan(ageMinutes = 695, captureTimeUtcMs = CAPTURE_MS - 60_000)
        assertIs<Oop2Outcome.Ok<*>>(bridge().decodeBle(request(previous)))
    }

    @Test
    fun aMinuteBeyondSixteenDaysWithoutAPreviousMinuteIsRejected() {
        replyWith(bleReplyJson())
        val farAnchor = LastScan(ageMinutes = 16 * 24 * 60 + 1, captureTimeUtcMs = CAPTURE_MS)
        val far = BleDecodeRequest(TAG_SERIAL, TAG_ID, packet, CAPTURE_MS, farAnchor, null)
        bridge(timeoutMs = 50).decodeBle(far)
        assertEquals("cgm_direct.reply_sensor_time", logger.codes.first())
    }

    @Test
    fun anEmptyOrMissingTrendWithOurRowIdIsOop2Declining() {
        replyWith(bleReplyJson(trend = emptyList()))
        assertEquals(Oop2Outcome.Refused(RefusalReason.Oop2Refused), bridge().decodeBle(request()))
        replyWith(bleReplyJson(trend = null))
        assertEquals(Oop2Outcome.Refused(RefusalReason.Oop2Refused), bridge().decodeBle(request()))
    }

    @Test
    fun aMalformedReplyIsDroppedAndTheRequestTimesOut() {
        replyWith("not json")
        val outcome = bridge(timeoutMs = 50).decodeBle(request())
        assertEquals(Oop2Outcome.Refused(RefusalReason.Timeout), outcome)
        assertEquals("cgm_direct.reply_malformed", logger.codes.first())
    }

    @Test
    fun aChangedSignatureRefusesWithoutSending() {
        val changed = Oop2Bridge(
            channel,
            Oop2Pin(FakeSignature("bb22"), FakePinStore("aa11"), log),
            log,
            PID,
            100,
        )
        assertEquals(
            Oop2Outcome.Refused(RefusalReason.Oop2SignatureChanged),
            changed.decodeBle(request()),
        )
        assertEquals(0, channel.sent.size)
    }
}
