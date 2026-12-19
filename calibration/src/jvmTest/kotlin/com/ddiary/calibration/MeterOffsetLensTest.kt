package com.ddiary.calibration

import com.ddiary.domain.EventTime
import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MeterOffsetLensTest {
    private val lens = MeterOffsetLens()
    private val check = MeterCheck(meterMgDl = 100.0, time = at(0))

    private fun at(minutes: Long) = EventTime(BASE + minutes * 60_000L, 0)

    private fun flat(value: Double, from: Long = -15, to: Long = 15) =
        (from..to).map { FactoryMinute(at(it), value) }

    private fun evaluate(
        minutes: List<FactoryMinute>,
        meter: Double = 100.0,
        now: EventTime = at(15),
    ) = lens.evaluate(MeterCheck(meter, at(0)), minutes, now)

    private fun used(offset: Double, minutes: Long = 0) = UsedCheck(at(minutes), offset)

    @Test
    fun versionAndConstants() {
        assertEquals(1, MeterOffsetMethod.VERSION)
    }

    @Test
    fun pendingBeforeFifteenMinutesAndDecidedAtFifteen() {
        assertEquals(MeterCheckVerdict.Pending, lens.evaluate(check, flat(90.0), at(14)))
        assertEquals(MeterCheckVerdict.Pending, lens.evaluate(check, emptyList(), at(0)))
        assertIs<MeterCheckVerdict.Used>(lens.evaluate(check, flat(90.0), at(15)))
    }

    @Test
    fun pairsNearestMinuteWithinFiveMinutes() {
        val minutes = listOf(FactoryMinute(at(-5), 80.0), FactoryMinute(at(5), 90.0), FactoryMinute(at(15), 90.0))
        val verdict = assertIs<MeterCheckVerdict.Used>(evaluate(minutes))
        assertEquals(80.0, verdict.pairedFactoryMgDl)
        assertEquals(15.0, verdict.offsetMgDl)
        val nearer = minutes + FactoryMinute(at(2), 95.0)
        assertEquals(95.0, assertIs<MeterCheckVerdict.Used>(evaluate(nearer)).pairedFactoryMgDl)
    }

    @Test
    fun noPairWithinFiveMinutesIsNoSensorData() {
        val minutes = listOf(FactoryMinute(at(-6), 90.0), FactoryMinute(at(6), 90.0), FactoryMinute(at(-15), 90.0))
        assertEquals(MeterCheckVerdict.NoSensorData, evaluate(minutes))
    }

    @Test
    fun emptyOrSingleMinuteIsNoSensorData() {
        assertEquals(MeterCheckVerdict.NoSensorData, evaluate(emptyList()))
        assertEquals(MeterCheckVerdict.NoSensorData, evaluate(listOf(FactoryMinute(at(0), 90.0))))
    }

    @Test
    fun minutesOutsideRateWindowDoNotCount() {
        val minutes = listOf(FactoryMinute(at(0), 90.0), FactoryMinute(at(16), 90.0), FactoryMinute(at(-16), 90.0))
        assertEquals(MeterCheckVerdict.NoSensorData, evaluate(minutes))
    }

    @Test
    fun nonFiniteMinutesAreIgnored() {
        val minutes = listOf(FactoryMinute(at(0), Double.NaN), FactoryMinute(at(1), 90.0))
        assertEquals(MeterCheckVerdict.NoSensorData, evaluate(minutes))
    }

    @Test
    fun rateGuardAtExactlyOnePointOneIsUsedBothDirections() {
        val rising = listOf(FactoryMinute(at(-5), 100.0), FactoryMinute(at(5), 111.0))
        val falling = listOf(FactoryMinute(at(-5), 111.0), FactoryMinute(at(5), 100.0))
        assertEquals(1.1, assertIs<MeterCheckVerdict.Used>(evaluate(rising)).rateMgDlPerMin)
        assertEquals(-1.1, assertIs<MeterCheckVerdict.Used>(evaluate(falling)).rateMgDlPerMin)
    }

    @Test
    fun rateGuardAboveOnePointOneIsFastChangeBothDirections() {
        val rising = listOf(FactoryMinute(at(-5), 100.0), FactoryMinute(at(5), 111.1))
        val falling = listOf(FactoryMinute(at(-5), 111.1), FactoryMinute(at(5), 100.0))
        assertEquals(MeterCheckVerdict.FastChange, evaluate(rising))
        assertEquals(MeterCheckVerdict.FastChange, evaluate(falling))
    }

    @Test
    fun leastSquaresRateOfARampEqualsItsSlope() {
        val ramp = (-15L..15L).map { FactoryMinute(at(it), 100.0 + 0.8 * it) }
        val verdict = assertIs<MeterCheckVerdict.Used>(evaluate(ramp, meter = 100.0))
        assertTrue(abs(verdict.rateMgDlPerMin - 0.8) < 1e-12)
        assertEquals(100.0, verdict.pairedFactoryMgDl)
    }

    @Test
    fun leastSquaresUsesAllMinutesNotJustTheEnds() {
        val noisy = (-15L..15L).map { FactoryMinute(at(it), 100.0 + if (it == 15L) 40.0 else 0.0) }
        val verdict = assertIs<MeterCheckVerdict.Used>(evaluate(noisy))
        assertTrue(verdict.rateMgDlPerMin in 0.0..1.1)
    }

    @Test
    fun tooFarAtNinetyBothSides() {
        assertIs<MeterCheckVerdict.Used>(evaluate(flat(100.0), meter = 190.0))
        assertEquals(MeterCheckVerdict.TooFar, evaluate(flat(100.0), meter = 190.1))
        assertIs<MeterCheckVerdict.Used>(evaluate(flat(200.0), meter = 110.0))
        assertEquals(MeterCheckVerdict.TooFar, evaluate(flat(200.0), meter = 109.9))
    }

    @Test
    fun offsetIsClampedAtMinusSixtyAndPlusFifteen() {
        assertEquals(-60.0, assertIs<MeterCheckVerdict.Used>(evaluate(flat(160.0), meter = 100.0)).offsetMgDl)
        assertEquals(-60.0, assertIs<MeterCheckVerdict.Used>(evaluate(flat(150.0), meter = 90.0)).offsetMgDl)
        assertEquals(-59.5, assertIs<MeterCheckVerdict.Used>(evaluate(flat(150.0), meter = 90.5)).offsetMgDl)
        assertEquals(15.0, assertIs<MeterCheckVerdict.Used>(evaluate(flat(100.0), meter = 115.0)).offsetMgDl)
        assertEquals(15.0, assertIs<MeterCheckVerdict.Used>(evaluate(flat(100.0), meter = 130.0)).offsetMgDl)
        assertEquals(14.5, assertIs<MeterCheckVerdict.Used>(evaluate(flat(100.0), meter = 114.5)).offsetMgDl)
    }

    @Test
    fun offsetIsNotRounded() {
        val verdict = assertIs<MeterCheckVerdict.Used>(evaluate(flat(100.123), meter = 95.0))
        assertEquals(95.0 - 100.123, verdict.offsetMgDl)
    }

    @Test
    fun forwardDecayAtZeroTwelveAndTwentyFourHours() {
        val checks = listOf(used(-20.0))
        assertEquals(-20.0, lens.offsetAt(at(0), checks))
        assertEquals(-10.0, lens.offsetAt(at(12 * 60), checks))
        assertEquals(-5.0, lens.offsetAt(at(24 * 60), checks))
    }

    @Test
    fun noCheckMeansZero() {
        assertEquals(0.0, lens.offsetAt(at(0), emptyList()))
        assertEquals(0.0, lens.offsetAt(at(-121), listOf(used(10.0))))
    }

    @Test
    fun backwardFadeAtTheCheckOneAndTwoHoursBefore() {
        val checks = listOf(used(-20.0))
        assertEquals(-20.0, lens.offsetAt(at(0), checks))
        assertEquals(-10.0, lens.offsetAt(at(-60), checks))
        assertEquals(-5.0, lens.offsetAt(at(-90), checks))
        assertEquals(0.0, lens.offsetAt(at(-120), checks))
        assertEquals(0.0, lens.offsetAt(at(-121), checks))
    }

    @Test
    fun laterCheckReplacesTheEarlierForwardValueFromTwoHoursBeforeIt() {
        val checks = listOf(used(-20.0, 0), used(-10.0, 360))
        assertEquals(-20.0 * 0.5.pow(200.0 / 60.0 / 12.0), lens.offsetAt(at(200), checks))
        assertEquals(-10.0 * 0.5, lens.offsetAt(at(300), checks))
        assertEquals(-10.0, lens.offsetAt(at(360), checks))
        assertEquals(-5.0, lens.offsetAt(at(360 + 12 * 60), checks))
        // 2 h before the later check it has weight 0 and does not cover: the earlier forward value applies.
        assertEquals(-20.0 * 0.5.pow(4.0 / 12.0), lens.offsetAt(at(240), checks))
        assertEquals(-10.0 * 0.125, lens.offsetAt(at(255), checks))
    }

    @Test
    fun checksInAnyOrderGiveTheSameOffsets() {
        val ordered = listOf(used(-20.0, 0), used(-10.0, 360), used(5.0, 700))
        val shuffled = listOf(ordered[2], ordered[0], ordered[1])
        for (minute in listOf(-100L, 0, 200, 300, 350, 360, 600, 650, 700, 2000)) {
            assertEquals(lens.offsetAt(at(minute), ordered), lens.offsetAt(at(minute), shuffled))
        }
    }

    @Test
    fun lensAddsOffsetToFactoryWithoutRounding() {
        val shown = MeterOffsetCalibrationLens(listOf(used(-20.0))).apply(150.5, at(12 * 60))
        assertEquals(140.5, shown)
        assertEquals(150.5, MeterOffsetCalibrationLens(emptyList()).apply(150.5, at(0)))
    }

    @Test
    fun lensNeverShowsBelowOneMgDl() {
        val checks = listOf(used(-60.0))
        val calibration = MeterOffsetCalibrationLens(checks)
        assertEquals(1.0, calibration.apply(40.0, at(0)))
        assertEquals(1.0, calibration.apply(61.0, at(0)))
        assertEquals(1.5, calibration.apply(61.5, at(0)))
        assertEquals(1.0, calibration.apply(Double.NaN, at(0)))
        assertEquals(1.0, calibration.apply(Double.POSITIVE_INFINITY, at(0)))
    }

    @Test
    fun sessionsAreIsolatedByTheChecksTheCallerPasses() {
        val other = MeterOffsetCalibrationLens(emptyList())
        assertEquals(100.0, other.apply(100.0, at(60)))
    }

    private companion object {
        const val BASE = 1_700_000_000_000L
    }
}
