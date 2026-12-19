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

    private fun request(previous: LastScan? = null) =
        BleDecodeRequest(TAG_SERIAL, TAG_ID, packet, CAPTURE_MS, previous)

    private fun replyWith(vararg replies: String?) {
        channel.onSend = { _, deliver -> replies.forEach(deliver) }
    }

    @Test
    fun aValidReplyIsOneMinuteReadingStampedWithTheCaptureTime() {
        replyWith(bleReplyJson(glucose = 123.456, minute = 700))
        val outcome = bridge().decodeBle(request(), BLE_FIELDS)
        val reading = assertIs<Oop2Outcome.Ok<DirectCgmEvent.MinuteReading>>(outcome).value
        assertEquals(DirectCgmEvent.MinuteReading(TAG_SERIAL, 700, CAPTURE_MS, 123.456), reading)
        assertEquals(emptyList(), logger.codes)
    }

    @Test
    fun theRequestCarriesThePacketTheCaptureTimeTheUidAndOurPid() {
        replyWith(bleReplyJson())
        bridge().decodeBle(request(), BLE_FIELDS)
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
        bridge().decodeBle(request(), BLE_FIELDS)
        assertEquals(1, during)
        assertEquals(0, channel.activeListeners)
    }

    @Test
    fun aWrongPidIsDroppedOnceAndTheGenuineReplyStillWins() {
        replyWith(bleReplyJson(pid = PID + 1), bleReplyJson())
        assertIs<Oop2Outcome.Ok<*>>(bridge().decodeBle(request(), BLE_FIELDS))
        assertEquals(listOf("cgm_direct.reply_wrong_pid"), logger.codes)
    }

    @Test
    fun anImplausibleValueIsDroppedAndTheRequestTimesOutAsCorrupt() {
        replyWith(bleReplyJson(glucose = 5000.0))
        val outcome = bridge(timeoutMs = 50).decodeBle(request(), BLE_FIELDS)
        assertEquals(Oop2Outcome.Refused(RefusalReason.CorruptImage), outcome)
        assertEquals(listOf("cgm_direct.reply_implausible", "cgm_direct.oop2_timeout"), logger.codes)
    }

    @Test
    fun aSensorClockRunningBackwardsIsRejected() {
        replyWith(bleReplyJson(minute = 600))
        val previous = LastScan(ageMinutes = 700, captureTimeUtcMs = CAPTURE_MS - 60_000)
        val outcome = bridge(timeoutMs = 50).decodeBle(request(previous), BLE_FIELDS)
        assertEquals(Oop2Outcome.Refused(RefusalReason.CorruptImage), outcome)
        assertEquals("cgm_direct.reply_sensor_time", logger.codes.first())
    }

    @Test
    fun aSensorClockRunningFasterThanRealTimeIsRejected() {
        replyWith(bleReplyJson(minute = 720))
        val previous = LastScan(ageMinutes = 700, captureTimeUtcMs = CAPTURE_MS - 60_000)
        bridge(timeoutMs = 50).decodeBle(request(previous), BLE_FIELDS)
        assertEquals("cgm_direct.reply_sensor_time", logger.codes.first())
    }

    @Test
    fun aMinuteWithinRealTimePacePlusSlackIsAccepted() {
        replyWith(bleReplyJson(minute = 706))
        val previous = LastScan(ageMinutes = 700, captureTimeUtcMs = CAPTURE_MS - 60_000)
        assertIs<Oop2Outcome.Ok<*>>(bridge().decodeBle(request(previous), BLE_FIELDS))
    }

    @Test
    fun withoutAPreviousScanTheMinuteMustBeWithinSixteenDays() {
        replyWith(bleReplyJson(minute = 16 * 24 * 60 + 1))
        bridge(timeoutMs = 50).decodeBle(request(), BLE_FIELDS)
        assertEquals("cgm_direct.reply_sensor_time", logger.codes.first())
    }

    @Test
    fun aReplyWithoutTheGlucoseOrTheMinuteIsOop2Declining() {
        replyWith(bleReplyJson(glucose = null))
        assertEquals(Oop2Outcome.Refused(RefusalReason.Oop2Refused), bridge().decodeBle(request(), BLE_FIELDS))
        replyWith(bleReplyJson(minute = null))
        assertEquals(Oop2Outcome.Refused(RefusalReason.Oop2Refused), bridge().decodeBle(request(), BLE_FIELDS))
    }

    @Test
    fun aMalformedReplyIsDroppedAndTheRequestTimesOut() {
        replyWith("not json")
        val outcome = bridge(timeoutMs = 50).decodeBle(request(), BLE_FIELDS)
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
            changed.decodeBle(request(), BLE_FIELDS),
        )
        assertEquals(0, channel.sent.size)
    }
}
