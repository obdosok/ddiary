package com.ddiary.forecast.cli

import com.ddiary.forecast.ForecastReading
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.model.BolusDose
import com.ddiary.model.CarbsOnBoard
import com.ddiary.model.MealAbsorption
import com.ddiary.model.MealCarbs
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
        val totals = Macronutrients(40.0, proteinGrams = 30.0, fatGrams = 30.0)
        assertEquals(MealAbsorption.partsOf(100 * MIN, emptyList(), totals), case.context.meals.single().parts)
        assertEquals(390.0, case.context.meals.single().fatProteinKcal)
        assertEquals(CarbsOnBoard.at(120 * MIN, case.context.meals.single().parts), case.context.snapshot.cobGrams)
        assertEquals(1, case.context.snapshot.bolusDoses.size)
        assertTrue(case.context.snapshot.iobUnits in 0.1..4.0)
        assertTrue(case.context.snapshot.cobGrams in 0.1..40.0)
        assertEquals(240, case.context.horizonMinutes)
        assertTrue(case.context.hypotheticalDoses.isEmpty())
        val early = builder(readings, meals, doses).build(60).cases.first { it.context.nowMs == 60 * MIN }
        assertTrue(early.context.meals.isEmpty() && early.context.snapshot.iobUnits == 0.0)
    }

    @Test
    fun aTotalsOnlyRowKeepsOnePartOfItsCarbsAtTheMealTimeWithoutLag() {
        val readings = (0..300 step 5).map { reading(it.toLong()) }
        val meals = listOf(MealRow(100 * MIN, 40.0, null, null), MealRow(105 * MIN, 30.0, 5.0, 8.0))
        val case = builder(readings, meals).build(60).cases.first { it.context.nowMs == 120 * MIN }
        assertEquals(listOf(MealCarbs(100 * MIN, 40.0, 60.0, 0.0)), case.context.meals[0].parts)
        val second = case.context.meals[1].parts.single()
        assertEquals(105 * MIN to 30.0, second.timeMs to second.carbsGrams)
        assertEquals(0.0, second.lagMinutes)
    }

    @Test
    fun aRowWithComponentsGivesOnePartPerComponentWithCarbs() {
        val readings = (0..300 step 5).map { reading(it.toLong()) }
        fun component(carbs: Double, fat: Double, texture: MealTexture?, share: Double?) = MealComponent(
            "c", NaturalUnit.PORTION, 1.0, Macronutrients(carbs, 0.0, fat), texture = texture, sugarsShare = share,
        )
        val beer = component(20.0, 0.0, MealTexture.LIQUID, 0.05)
        val nuts = component(6.0, 25.0, MealTexture.SOLID, null)
        val butter = component(0.0, 8.0, null, null)
        val row = MealRow(100 * MIN, 26.0, null, null, listOf(beer, nuts, butter))
        val case = builder(readings, listOf(row)).build(60).cases.first { it.context.nowMs == 120 * MIN }
        val totals = Macronutrients(26.0, 0.0, 33.0)
        val meal = case.context.meals.single()
        assertEquals(MealAbsorption.partsOf(100 * MIN, listOf(beer, nuts, butter), totals), meal.parts)
        assertEquals(listOf(3.0, 30.0), meal.parts.map { it.lagMinutes })
        assertEquals(297.0, meal.fatProteinKcal, 1e-9)
    }
}
