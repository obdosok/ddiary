package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FramReplyCheckTest {
    private val patch = PatchInfo(PATCH_BYTES)

    private fun request(previous: LastScan? = null, patchInfo: PatchInfo = patch) =
        FramRequest(TAG_SERIAL, TAG_ID, patchInfo, ByteArray(344), CAPTURE_MS, previous)

    private fun reply(
        image: ByteArray? = syntheticImage(),
        rowId: Int = PID,
        trend: List<Double>? = List(16) { 100.5 + it },
        history: List<Double>? = List(32) { 90.25 + it },
    ) = Oop2FramReply(rowId, image, trend, history)

    private fun verdict(reply: Oop2FramReply?, request: FramRequest = request()) =
        FramReplyCheck.verify(reply, request, PID)

    private fun rejection(v: Verdict<DecodedFram>) = assertIs<Verdict.Rejected>(v).reason

    @Test
    fun validReplyBuildsReadingsFromBothRings() {
        val decoded = assertIs<Verdict.Accepted<DecodedFram>>(verdict(reply())).value
        val minutes = decoded.readings.map { it.sensorMinute }
        assertEquals(minutes.sorted(), minutes)
        assertEquals(minutes.distinct(), minutes)
        assertTrue(600 in minutes && 585 in minutes && 570 in minutes)
    }

    @Test
    fun readingsKeepTheExactValueAndTheCaptureRelativeTime() {
        val decoded = assertIs<Verdict.Accepted<DecodedFram>>(verdict(reply())).value
        val newest = decoded.readings.last()
        assertEquals(600, newest.sensorMinute)
        assertEquals(CAPTURE_MS, newest.timeUtcMs)
        assertEquals(100.5, newest.factoryMgDl) // OOP2 index 0 is the newest minute
        val older = decoded.readings.first { it.sensorMinute == 570 }
        assertEquals(CAPTURE_MS - 30 * 60_000L, older.timeUtcMs)
    }

    @Test
    fun aMinuteInBothRingsComesFromTheTrendRing() {
        val decoded = assertIs<Verdict.Accepted<DecodedFram>>(verdict(reply())).value
        val shared = decoded.readings.single { it.sensorMinute == 585 }
        assertEquals(100.5 + 15, shared.factoryMgDl)
    }

    @Test
    fun missingReplyIsMalformed() {
        assertEquals(ReplyRejection.MalformedReply, rejection(verdict(null)))
    }

    @Test
    fun wrongProcessIdIsRejected() {
        assertEquals(ReplyRejection.WrongRequestId, rejection(verdict(reply(rowId = PID + 1))))
    }

    @Test
    fun missingOrEmptyDecodedBufferIsOop2Declining() {
        assertEquals(Verdict.Declined, verdict(reply(image = null)))
        assertEquals(Verdict.Declined, verdict(reply(image = ByteArray(0))))
    }

    @Test
    fun wrongLengthIsRejected() {
        assertEquals(ReplyRejection.WrongLength, rejection(verdict(reply(image = ByteArray(343)))))
    }

    @Test
    fun badRingIndexIsRejectedAsWrongShape() {
        assertEquals(ReplyRejection.WrongLength, rejection(verdict(reply(image = syntheticImage(trendNext = 16)))))
    }

    @Test
    fun badCrcIsRejected() {
        val img = syntheticImage()
        img[100] = (img[100].toInt() xor 1).toByte()
        assertEquals(ReplyRejection.BadCrc, rejection(verdict(reply(image = img))))
    }

    @Test
    fun sensorAgeMustFollowTheLastScanAtRealTimePace() {
        val previous = LastScan(ageMinutes = 590, captureTimeUtcMs = CAPTURE_MS - 10 * 60_000L)
        assertIs<Verdict.Accepted<DecodedFram>>(verdict(reply(), request(previous)))
        val tooOld = LastScan(ageMinutes = 601, captureTimeUtcMs = CAPTURE_MS - 10 * 60_000L)
        assertEquals(ReplyRejection.SensorTimeMismatch, rejection(verdict(reply(), request(tooOld))))
        val tooFast = LastScan(ageMinutes = 400, captureTimeUtcMs = CAPTURE_MS - 10 * 60_000L)
        assertEquals(ReplyRejection.SensorTimeMismatch, rejection(verdict(reply(), request(tooFast))))
    }

    @Test
    fun withoutALastScanTheAgeMustBeWithinTheSensorLifetime() {
        val absurd = syntheticImage(age = 30_000)
        assertEquals(ReplyRejection.SensorTimeMismatch, rejection(verdict(reply(image = absurd))))
    }

    @Test
    fun anyImplausibleValueRejectsTheWholeReply() {
        for (bad in listOf(0.0, 29.9, 500.1, Double.NaN)) {
            val trend = List(16) { 100.0 }.toMutableList().also { it[4] = bad }
            assertEquals(ReplyRejection.ImplausibleValue, rejection(verdict(reply(trend = trend))), "value $bad")
        }
        val edge = List(16) { 30.0 }.toMutableList().also { it[4] = 500.0 }
        assertIs<Verdict.Accepted<DecodedFram>>(verdict(reply(trend = edge)))
    }

    @Test
    fun glucoseArraysTooShortForTheRingSlotsAreWrongLength() {
        assertEquals(ReplyRejection.WrongLength, rejection(verdict(reply(trend = List(15) { 100.0 }))))
        assertEquals(ReplyRejection.WrongLength, rejection(verdict(reply(history = null))))
    }

    @Test
    fun warmUpAndNotStartedGiveAnImageWithoutReadingsAndIgnoreJunkValues() {
        val junk = List(16) { 0.0 }
        for (state in listOf(0x01, 0x02)) {
            val decoded = assertIs<Verdict.Accepted<DecodedFram>>(
                verdict(reply(image = syntheticImage(state = state, age = 30), trend = junk, history = junk)),
            ).value
            assertTrue(decoded.readings.isEmpty())
        }
    }
}
