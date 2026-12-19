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

    private fun assertClose(expected: Double, actual: Double) =
        assertTrue(abs(expected - actual) < 1e-9, "expected $expected but was $actual")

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
        assertEquals(MeterCheckVerdict.NoSensorData(pairedFactoryMgDl = null, rateMgDlPerMin = 0.0), evaluate(minutes))
    }

    @Test
    fun emptyOrSingleMinuteIsNoSensorDataWithWhatIsKnown() {
        assertEquals(MeterCheckVerdict.NoSensorData(null, null), evaluate(emptyList()))
        assertEquals(
            MeterCheckVerdict.NoSensorData(pairedFactoryMgDl = 90.0, rateMgDlPerMin = null),
            evaluate(listOf(FactoryMinute(at(0), 90.0))),
        )
    }

    @Test
    fun minutesOutsideRateWindowDoNotCount() {
        val minutes = listOf(FactoryMinute(at(0), 90.0), FactoryMinute(at(16), 90.0), FactoryMinute(at(-16), 90.0))
        assertEquals(MeterCheckVerdict.NoSensorData(90.0, null), evaluate(minutes))
    }

    @Test
    fun nonFiniteMinutesAreIgnored() {
        val minutes = listOf(FactoryMinute(at(0), Double.NaN), FactoryMinute(at(1), 90.0))
        assertEquals(MeterCheckVerdict.NoSensorData(90.0, null), evaluate(minutes))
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
        val fastUp = assertIs<MeterCheckVerdict.FastChange>(evaluate(rising))
        val fastDown = assertIs<MeterCheckVerdict.FastChange>(evaluate(falling))
        assertEquals(100.0, fastUp.pairedFactoryMgDl)
        assertClose(1.11, fastUp.rateMgDlPerMin)
        assertEquals(111.1, fastDown.pairedFactoryMgDl)
        assertClose(-1.11, fastDown.rateMgDlPerMin)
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
        assertEquals(MeterCheckVerdict.TooFar(100.0, 0.0), evaluate(flat(100.0), meter = 190.1))
        assertIs<MeterCheckVerdict.Used>(evaluate(flat(200.0), meter = 110.0))
        assertEquals(MeterCheckVerdict.TooFar(200.0, 0.0), evaluate(flat(200.0), meter = 109.9))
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
    fun laterCheckBlendsWithTheValueThatAppliedBeforeIt() {
        val checks = listOf(used(-20.0, 0), used(-10.0, 360))
        assertEquals(-20.0 * 0.5.pow(200.0 / 60.0 / 12.0), lens.offsetAt(at(200), checks))
        // weight 0.5 at 1 h before the later check: blend of -10 and the earlier forward value, not -10 * 0.5.
        assertClose(0.5 * -10.0 + 0.5 * (-20.0 * 0.5.pow(300.0 / 60.0 / 12.0)), lens.offsetAt(at(300), checks))
        assertEquals(-10.0, lens.offsetAt(at(360), checks))
        assertEquals(-5.0, lens.offsetAt(at(360 + 12 * 60), checks))
        // 2 h before the later check it has weight 0 and does not cover: the earlier forward value applies.
        assertEquals(-20.0 * 0.5.pow(4.0 / 12.0), lens.offsetAt(at(240), checks))
        assertClose(0.125 * -10.0 + 0.875 * (-20.0 * 0.5.pow(255.0 / 60.0 / 12.0)), lens.offsetAt(at(255), checks))
    }

    @Test
    fun aCheckThreeHoursAfterAnotherFadesFromTheEarlierForwardValue() {
        // A at t0 and B at t0+3h, both -40: the old code returned about -0.3 at t0+1h01.
        val checks = listOf(used(-40.0, 0), used(-40.0, 180))
        fun expected(minute: Long): Double {
            val weight = 1.0 - (180 - minute) / 120.0
            return weight * -40.0 + (1.0 - weight) * (-40.0 * 0.5.pow(minute / 60.0 / 12.0))
        }
        assertEquals(-40.0 * 0.5.pow(1.0 / 12.0), lens.offsetAt(at(60), checks))
        assertClose(expected(61), lens.offsetAt(at(61), checks))
        assertClose(expected(120), lens.offsetAt(at(120), checks))
        assertClose(expected(179), lens.offsetAt(at(179), checks))
        assertEquals(-40.0, lens.offsetAt(at(180), checks))
    }

    @Test
    fun aLaterCheckWithTheSameOffsetHasNoJumpAroundIt() {
        val checks = listOf(used(-40.0, 0), used(-40.0, 180))
        val values = (0L..180L).map { lens.offsetAt(at(it), checks) }
        for (index in 0 until values.lastIndex) {
            assertTrue(abs(values[index + 1] - values[index]) < 0.1, "jump at minute $index")
        }
        assertTrue(values.all { it in -40.0..0.0 })
    }

    @Test
    fun aLaterCheckWithADifferentOffsetHasNoJumpAtItsTime() {
        val checks = listOf(used(-40.0, 0), used(-20.0, 180))
        val before = lens.offsetAt(at(179), checks)
        val atCheck = lens.offsetAt(at(180), checks)
        assertEquals(-20.0, atCheck)
        // The jump at the check is the weight step 1/120 times the difference, far below the offsets' gap.
        assertTrue(abs(atCheck - before) < 20.0 / 120.0 + 0.01)
    }

    @Test
    fun twoLaterChecksInsideTheWindowBlendNewestFirst() {
        // A -20 at 0, B1 -10 at 240, B2 -30 at 300; at 200 the newest later check is B2 (gap 100, weight 1/6),
        // and the value before it is B1's blend with A (B1 gap 40, weight 2/3).
        val checks = listOf(used(-20.0, 0), used(-10.0, 240), used(-30.0, 300))
        val forwardA = -20.0 * 0.5.pow(200.0 / 60.0 / 12.0)
        val beforeB2 = (2.0 / 3.0) * -10.0 + (1.0 / 3.0) * forwardA
        assertClose((1.0 / 6.0) * -30.0 + (5.0 / 6.0) * beforeB2, lens.offsetAt(at(200), checks))
        // At B1 the later check B2 (gap 60, weight 0.5) blends with B1's own forward value.
        assertClose(0.5 * -30.0 + 0.5 * -10.0, lens.offsetAt(at(240), checks))
    }

    @Test
    fun blendedOffsetNeverLeavesTheClampRange() {
        val checks = listOf(
            used(-60.0, 0), used(15.0, 50), used(-60.0, 100),
            used(15.0, 110), used(-45.0, 400), used(10.0, 420),
        )
        for (minute in -600L..1500L step 3) {
            val value = lens.offsetAt(at(minute), checks)
            assertTrue(value >= -60.0 - 1e-9 && value <= 15.0 + 1e-9, "out of range at $minute: $value")
        }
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
        val shown = MeterOffsetCalibrationLens(listOf(used(-20.0))).apply(150.5, at(12 * 60), SERIAL)
        assertEquals(140.5, shown)
        assertEquals(150.5, MeterOffsetCalibrationLens(emptyList()).apply(150.5, at(0), SERIAL))
    }

    @Test
    fun lensNeverShowsBelowOneMgDl() {
        val checks = listOf(used(-60.0))
        val calibration = MeterOffsetCalibrationLens(checks)
        assertEquals(1.0, calibration.apply(40.0, at(0), SERIAL))
        assertEquals(1.0, calibration.apply(61.0, at(0), SERIAL))
        assertEquals(1.5, calibration.apply(61.5, at(0), SERIAL))
        assertEquals(1.0, calibration.apply(Double.NaN, at(0), SERIAL))
        assertEquals(1.0, calibration.apply(Double.POSITIVE_INFINITY, at(0), SERIAL))
    }

    @Test
    fun sessionsAreIsolatedByTheChecksTheCallerPasses() {
        val other = MeterOffsetCalibrationLens(emptyList())
        assertEquals(100.0, other.apply(100.0, at(60), SERIAL))
    }

    private companion object {
        const val BASE = 1_700_000_000_000L
        const val SERIAL = "SN1"
    }
}
