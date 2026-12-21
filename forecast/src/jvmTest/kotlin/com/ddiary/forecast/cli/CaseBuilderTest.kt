package com.ddiary.forecast.cli

import com.ddiary.forecast.ForecastReading
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.model.BolusDose
import com.ddiary.domain.meal.MealRecord
import com.ddiary.model.MealTimeline
import com.ddiary.model.MealTiming
import com.ddiary.model.TimedMeal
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

    private fun component(carbs: Double, fat: Double, texture: MealTexture?, share: Double?) = MealComponent(
        "c", NaturalUnit.PORTION, 1.0, Macronutrients(carbs, 0.0, fat), texture = texture, sugarsShare = share,
    )

    private fun timeline(row: MealRecord, atMs: Long, originMs: Long) =
        MealTimeline.of(listOf(TimedMeal(atMs, row)), emptyList(), originMs + 240 * MIN)

    @Test
    fun mealsAndDosesFeedTheSnapshotThroughOneCarbAppearance() {
        val readings = (0..1_200 step 5).map { reading(it.toLong()) }
        val meals = listOf(
            MealRow(100 * MIN, 40.0, 30.0, 30.0),
            MealRow(110 * MIN, 0.0, null, null),
            MealRow(1_100 * MIN, 20.0, null, null),
        )
        val doses = listOf(BolusDose(100 * MIN, 4.0, "fiasp"), BolusDose(1_100 * MIN, 1.0, "fiasp"))
        val case = builder(readings, meals, doses).build(60).cases.first { it.context.nowMs == 120 * MIN }
        val snapshot = case.context.snapshot
        val expected = timeline(MealRecord("meal", emptyList(), 40.0, 30.0, 30.0), 100 * MIN, 120 * MIN)
        assertEquals(expected.timings, snapshot.mealTimings)
        assertEquals(390.0, snapshot.mealTimings.single().fatProteinKcal)
        assertEquals(expected.appearance.onBoardAt(120 * MIN), snapshot.cobGrams, 1e-9)
        assertEquals(expected.appearance.rateAt(150 * MIN), snapshot.carbAppearance.rateAt(150 * MIN), 1e-12)
        assertEquals(1, snapshot.bolusDoses.size)
        assertTrue(snapshot.iobUnits in 0.1..4.0)
        assertTrue(snapshot.cobGrams in 0.1..40.0)
        assertEquals(240, case.context.horizonMinutes)
        assertTrue(case.context.hypotheticalDoses.isEmpty())
        val early = builder(readings, meals, doses).build(60).cases.first { it.context.nowMs == 60 * MIN }
        assertTrue(early.context.snapshot.mealTimings.isEmpty() && early.context.snapshot.iobUnits == 0.0)
        assertEquals(0.0, early.context.snapshot.carbAppearance.rateAt(90 * MIN))
    }

    @Test
    fun mealsAreTakenEightHoursBackAndDosesSixHoursBack() {
        val readings = (0..900 step 5).map { reading(it.toLong()) }
        val meals = listOf(MealRow(0, 40.0, null, null))
        val doses = listOf(BolusDose(0, 4.0, "fiasp"))
        val atSevenHours = builder(readings, meals, doses).build(60).cases.first { it.context.nowMs == 420 * MIN }
        assertEquals(1, atSevenHours.context.snapshot.mealTimings.size)
        assertTrue(atSevenHours.context.snapshot.bolusDoses.isEmpty())
        val atNineHours = builder(readings, meals, doses).build(60).cases.first { it.context.nowMs == 540 * MIN }
        assertTrue(atNineHours.context.snapshot.mealTimings.isEmpty())
    }

    @Test
    fun aTotalsOnlyRowIsOneComponentOfItsTotalsAndEachMealHasATiming() {
        val readings = (0..300 step 5).map { reading(it.toLong()) }
        val meals = listOf(MealRow(100 * MIN, 40.0, null, null), MealRow(105 * MIN, 30.0, 5.0, 8.0))
        val case = builder(readings, meals).build(60).cases.first { it.context.nowMs == 120 * MIN }
        val timings = case.context.snapshot.mealTimings
        assertEquals(listOf(100 * MIN, 105 * MIN), timings.map { it.timeMs })
        assertEquals(listOf(0.0, 5.0 * 9.0 + 8.0 * 4.0), timings.map { it.fatProteinKcal })
    }

    @Test
    fun aCarbFreeRowSlowsTheMealBeforeItWithoutATiming() {
        val readings = (0..300 step 5).map { reading(it.toLong()) }
        val buckwheat = MealRow(100 * MIN, 62.0, 39.0, 42.0)
        val cutlet = MealRow(105 * MIN, 0.0, 39.0, 42.0)
        fun built(meals: List<MealRow>) =
            builder(readings, meals).build(60).cases.first { it.context.nowMs == 120 * MIN }.context.snapshot
        val alone = built(listOf(buckwheat))
        val together = built(listOf(buckwheat, cutlet))
        assertEquals(1, together.mealTimings.size)
        assertTrue(checkNotNull(together.mealTimings.single().halfAbsorbedAtMs) >
            checkNotNull(alone.mealTimings.single().halfAbsorbedAtMs))
    }

    @Test
    fun aRowWithComponentsTakesItsKcalFromTheComponents() {
        val readings = (0..300 step 5).map { reading(it.toLong()) }
        val beer = component(20.0, 0.0, MealTexture.LIQUID, 0.05)
        val nuts = component(6.0, 25.0, MealTexture.SOLID, null)
        val butter = component(0.0, 8.0, null, null)
        val row = MealRow(100 * MIN, 26.0, null, null, listOf(beer, nuts, butter))
        val case = builder(readings, listOf(row)).build(60).cases.first { it.context.nowMs == 120 * MIN }
        assertEquals(297.0, case.context.snapshot.mealTimings.single().fatProteinKcal, 1e-9)
        assertTrue(case.context.snapshot.cobGrams in 0.1..26.0)
    }

    @Test
    fun theReadingsBeforeAMealDecideTheRescueDetector() {
        val dextrose = MealRow(100 * MIN, 15.0, null, null, listOf(component(15.0, 0.0, null, null)))
        val flat = (0..300 step 5).map { reading(it.toLong()) }
        val low = (0..300 step 5).map { reading(it.toLong(), if (it in 80..100) 60.0 else 120.0) }
        fun cob(readings: List<ForecastReading>) =
            builder(readings, listOf(dextrose)).build(60).cases.first { it.context.nowMs == 120 * MIN }
                .context.snapshot.cobGrams
        assertTrue(cob(low) < cob(flat))
    }
}
