package com.ddiary.forecast.cli

import com.ddiary.forecast.ForecastReading
import com.ddiary.forecast.MealSpeedClass
import com.ddiary.model.BolusDose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val MIN = 60_000L

class CaseBuilderTest {
    private val model = ManualModel(isf = 50.0, carbFactor = 4.0)

    private fun reading(minute: Long, mgDl: Double = 120.0) = ForecastReading(minute * MIN, mgDl)

    private fun builder(
        readings: List<ForecastReading>,
        meals: List<MealRow> = emptyList(),
        doses: List<BolusDose> = emptyList(),
    ) = CaseBuilder(readings, meals, doses, model)

    @Test
    fun noContextReadingIsAfterItsOriginAndActualIsAfterOrigin() {
        val readings = (0..600 step 5).map { reading(it.toLong()) }
        val built = builder(readings).build(15)
        assertTrue(built.cases.isNotEmpty())
        for (case in built.cases) {
            assertTrue(case.context.readings.all { it.timeMs <= case.context.nowMs })
            assertTrue(case.context.readings.all { it.timeMs >= case.context.nowMs - 60 * MIN })
            assertTrue(case.actual.all { it.timeMs in case.context.nowMs + 1..case.context.nowMs + 240 * MIN })
        }
    }

    @Test
    fun casesNeedAReadingBeforeAndAfterTheOrigin() {
        val readings = listOf(reading(0), reading(100), reading(400))
        val built = builder(readings).build(10)
        val origins = built.cases.map { it.context.nowMs / MIN }
        assertEquals(listOf(0L, 10L, 20L, 30L, 40L, 50L, 60L, 160L), origins)
        assertEquals(41 - origins.size, built.skippedOrigins)
    }

    @Test
    fun mealsAndDosesOfTheLastSixHoursFeedTheSnapshotAndContext() {
        val readings = (0..900 step 5).map { reading(it.toLong()) }
        val meals = listOf(
            MealRow(100 * MIN, 40.0, 30.0, 30.0),
            MealRow(110 * MIN, 0.0, null, null),
            MealRow(700 * MIN, 20.0, null, null),
        )
        val doses = listOf(BolusDose(100 * MIN, 4.0, "fiasp"), BolusDose(700 * MIN, 1.0, "fiasp"))
        val case = builder(readings, meals, doses).build(60).cases.first { it.context.nowMs == 120 * MIN }
        assertEquals(listOf(MealSpeedClass.SLOW), case.context.meals.map { it.speedClass })
        assertEquals(1, case.context.snapshot.bolusDoses.size)
        assertTrue(case.context.snapshot.iobUnits in 0.1..4.0)
        assertTrue(case.context.snapshot.cobGrams in 0.1..40.0)
        assertEquals(240, case.context.horizonMinutes)
        assertTrue(case.context.hypotheticalDoses.isEmpty())
        val early = builder(readings, meals, doses).build(60).cases.first { it.context.nowMs == 60 * MIN }
        assertTrue(early.context.meals.isEmpty() && early.context.snapshot.iobUnits == 0.0)
    }
}
