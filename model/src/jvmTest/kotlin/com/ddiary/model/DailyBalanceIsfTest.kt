package com.ddiary.model

import com.ddiary.common.LocalOffsetResolver
import com.ddiary.diary.InsulinRecord
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR
private const val SLOT = 15 * MINUTE

class DailyBalanceIsfTest {
    private val start = 1_800_000_000_000L
    private val end = start + DAY
    private val window = BalanceWindow(100, start, end)

    /** 180 at the start, 120 at the end, 150 between them. */
    private val glucose = listOf(GlucosePoint(start, 180.0), GlucosePoint(end, 120.0)) +
        (2..93).map { GlucosePoint(start + it * SLOT, 150.0) }

    private fun day(
        meals: List<TimedMeal> = listOf(meal(start + HOUR, 200.0)),
        doses: List<InsulinRecord> = listOf(insulinRecord(start + HOUR, 20.0)),
        points: List<GlucosePoint> = glucose,
        k: Double = 4.0,
        of: BalanceWindow = window,
    ) = DailyBalanceIsf.day(of, meals, doses, points, k)

    private fun meal(timeMs: Long, carbs: Double?) =
        TimedMeal(timeMs, MealRecord(text = "meal", components = emptyList(), reportedCarbsGrams = carbs))

    private fun basal(timeMs: Long, units: Double, isAirShot: Boolean = false) =
        insulinRecord(timeMs, units, "tresiba", InsulinCategory.BASAL, isAirShot)

    @Test
    fun theValueIsStartPlusCarbsTimesTheFactorMinusEndPerBolusUnit() {
        val result = day(doses = listOf(insulinRecord(start + HOUR, 20.0), basal(start + HOUR, 18.0)))
        assertEquals(43.0, result.isfMgDlPerU!!, 1e-9) // (180 + 200 * 4 - 120) / 20
        assertNull(result.drop)
        assertEquals(20.0, result.bolusUnits)
        assertEquals(18.0, result.basalUnits)
        assertEquals(100L, result.epochDay)
    }

    @Test
    fun thePortionFactorScalesTheCarbsAndAirShotsAreNotInsulin() {
        val bread = MealComponent("bread", NaturalUnit.PIECE, 2.0, Macronutrients(50.0, 0.0, 0.0))
        val meals = listOf(TimedMeal(start + HOUR, MealRecord("", listOf(bread), portionFactor = 2.0)))
        val doses = listOf(
            insulinRecord(start + HOUR, 20.0),
            insulinRecord(start + HOUR, 3.0, isAirShot = true),
            basal(start + HOUR, 18.0),
            basal(start + HOUR, 2.0, isAirShot = true),
        )
        val result = day(meals, doses)
        assertEquals(43.0, result.isfMgDlPerU!!, 1e-9)
        assertEquals(20.0, result.bolusUnits)
        assertEquals(18.0, result.basalUnits)
    }

    @Test
    fun aRecordAtTheStartBelongsToTheWindowAndOneAtTheEndDoesNot() {
        val meals = listOf(meal(start - 1, 500.0), meal(start, 200.0), meal(end, 500.0))
        val doses = listOf(
            insulinRecord(start - 1, 50.0),
            insulinRecord(start, 20.0),
            insulinRecord(end, 50.0),
            basal(end, 9.0),
        )
        val result = day(meals, doses)
        assertEquals(43.0, result.isfMgDlPerU!!, 1e-9)
        assertEquals(0.0, result.basalUnits)
    }

    @Test
    fun theAnchorIsTheMedianWithin15Minutes() {
        val near = listOf(
            GlucosePoint(start - 16 * MINUTE, 400.0),
            GlucosePoint(start - 15 * MINUTE, 100.0),
            GlucosePoint(start, 300.0),
            GlucosePoint(start + 15 * MINUTE, 180.0),
        )
        assertEquals(43.0, day(points = near + glucose.drop(1)).isfMgDlPerU!!, 1e-9)
    }

    @Test
    fun withoutOneTheAnchorIsTheNearestReadingWithin120Minutes() {
        val rest = glucose.filter { it.timeMs > start + 3 * HOUR }
        val near = listOf(GlucosePoint(start - 120 * MINUTE, 180.0), GlucosePoint(start + 121 * MINUTE, 400.0))
        assertEquals(43.0, day(points = near + rest).isfMgDlPerU!!, 1e-9)
        val far = day(points = listOf(GlucosePoint(start - 121 * MINUTE, 180.0)) + rest)
        assertEquals(BalanceDrop.NO_ANCHOR, far.drop)
        assertNull(far.isfMgDlPerU)
        assertEquals(20.0, far.bolusUnits)
    }

    @Test
    fun theEndAnchorIsRequiredToo() {
        val noEnd = glucose.filter { it.timeMs < end - 3 * HOUR }
        assertEquals(BalanceDrop.NO_ANCHOR, day(points = noEnd).drop)
    }

    /** One reading in each of the first [slots] slots, and the end anchor. */
    private fun covering(slots: Int, of: BalanceWindow = window) =
        (0 until slots).map { GlucosePoint(of.startMs + it * SLOT, 150.0) } + GlucosePoint(of.endMs, 150.0)

    @Test
    fun under70PercentOfTheSlotsDropsTheDay() {
        assertNull(day(points = covering(68)).drop) // 70 % of 96 is 67.2
        assertEquals(BalanceDrop.LOW_COVERAGE, day(points = covering(67)).drop)
        val long = BalanceWindow(1, start, start + 25 * HOUR)
        assertNull(day(points = covering(70, long), of = long).drop) // exactly 70 % of 100
        assertEquals(BalanceDrop.LOW_COVERAGE, day(points = covering(69, long), of = long).drop)
    }

    @Test
    fun aMealWithUnknownCarbsDropsTheDay() {
        val result = day(meals = listOf(meal(start + HOUR, 200.0), meal(start + 2 * HOUR, null)))
        assertEquals(BalanceDrop.UNKNOWN_CARBS, result.drop)
        assertNull(result.isfMgDlPerU)
    }

    @Test
    fun under40GramsOfCarbsDropsTheDay() {
        assertNull(day(meals = listOf(meal(start + HOUR, 40.0))).drop)
        assertEquals(BalanceDrop.FEW_CARBS, day(meals = listOf(meal(start + HOUR, 39.9))).drop)
    }

    @Test
    fun under4BolusUnitsDropsTheDay() {
        assertNull(day(doses = listOf(insulinRecord(start, 4.0))).drop)
        assertEquals(BalanceDrop.FEW_BOLUS, day(doses = listOf(insulinRecord(start, 3.5), basal(start, 20.0))).drop)
    }

    @Test
    fun aResultOfZeroOrLessDropsTheDay() {
        val meals = listOf(meal(start + HOUR, 40.0))
        fun endingAt(mgDl: Double) = listOf(GlucosePoint(end, mgDl)) + glucose.filter { it.timeMs != end }
        assertEquals(BalanceDrop.NOT_POSITIVE, day(meals, points = endingAt(340.0)).drop) // 180 + 160 - 340
        assertEquals(BalanceDrop.NOT_POSITIVE, day(meals, points = endingAt(360.0)).drop)
        assertNull(day(meals, points = endingAt(339.0)).drop)
    }

    @Test
    fun theFirstMatchingReasonWins() {
        val result = day(meals = listOf(meal(start, null)), doses = emptyList(), points = covering(10))
        assertEquals(BalanceDrop.LOW_COVERAGE, result.drop)
        assertEquals(BalanceDrop.NO_ANCHOR, day(points = emptyList()).drop)
    }

    @Test
    fun aChangedCarbFactorScalesTheCarbTermOnly() {
        assertEquals(53.0, day(k = 5.0).isfMgDlPerU!!, 1e-9) // 43 + 200 * 1 / 20
    }

    /** Warsaw 2026: +01:00, +02:00 from 29 March 01:00 UTC to 25 October 01:00 UTC. */
    private val warsaw = object : LocalOffsetResolver {
        override fun offsetSecondsAt(utcEpochMs: Long): Int {
            val summer = ms("2026-03-29T01:00:00Z") until ms("2026-10-25T01:00:00Z")
            return if (utcEpochMs in summer) 7200 else 3600
        }
    }

    private fun ms(instant: String) = Instant.parse(instant).toEpochMilli()

    private fun epochDay(date: String) = LocalDate.parse(date).toEpochDay()

    @Test
    fun windowsRunFromLocal0400AndLast23Or25HoursOnAClockChange() {
        val spring = DailyBalanceIsf.windows(ms("2026-03-29T12:00:00Z"), warsaw, 2).last()
        assertEquals(
            BalanceWindow(epochDay("2026-03-28"), ms("2026-03-28T03:00:00Z"), ms("2026-03-29T02:00:00Z")),
            spring,
        )
        val autumn = DailyBalanceIsf.windows(ms("2026-10-25T12:00:00Z"), warsaw, 2).last()
        assertEquals(
            BalanceWindow(epochDay("2026-10-24"), ms("2026-10-24T02:00:00Z"), ms("2026-10-25T03:00:00Z")),
            autumn,
        )
    }

    @Test
    fun anUnfinishedWindowIsNotPartOfTheSeries() {
        fun dates(now: String) = DailyBalanceIsf.windows(ms(now), warsaw, 3).map { it.epochDay }
        val first = epochDay("2026-12-06")
        assertEquals(listOf(first, first + 1, first + 2), dates("2026-12-10T02:59:00Z")) // 03:59 local
        assertEquals(listOf(first + 1, first + 2, first + 3), dates("2026-12-10T03:00:00Z"))
    }

    private fun valued(day: Long, value: Double?) =
        BalanceDay(day, value, if (value == null) BalanceDrop.FEW_BOLUS else null, 0.0, 0.0)

    @Test
    fun theMedianNeedsFiveValidDaysAmongTheTenDates() {
        val values = listOf(10.0, 50.0, 20.0, 40.0, 30.0)
        val series = DailyBalanceIsf.series(values.mapIndexed { i, v -> valued(i.toLong(), v) })
        assertNull(series[3].medianMgDlPerU)
        assertEquals(30.0, series[4].medianMgDlPerU)
    }

    @Test
    fun theMedianRunsOverDroppedDaysAndStopsInAGap() {
        val days = (0L..19L).map { valued(it, if (it <= 5) it + 1.0 else null) }
        val medians = DailyBalanceIsf.series(days).map { it.medianMgDlPerU }
        assertEquals(3.5, medians[5]) // 1..6
        assertEquals(3.5, medians[9])
        assertEquals(4.0, medians[10]) // 2..6
        assertNull(medians[11]) // 3..6
    }

    @Test
    fun theSeriesKeepsTheLast90DaysAndUsesTheOnesBeforeForTheMedian() {
        val series = DailyBalanceIsf.series((0L until 99L).map { valued(it, 5.0) })
        assertEquals(90, series.size)
        assertEquals(9L, series.first().epochDay)
        assertEquals(5.0, series.first().medianMgDlPerU)
    }
}
