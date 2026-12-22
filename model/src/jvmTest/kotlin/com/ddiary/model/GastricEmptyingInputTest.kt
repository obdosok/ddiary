package com.ddiary.model

import com.ddiary.diary.GlucoseSample
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The adapter, the rescue detector and the glucose at the meal of spec 0011 Behavior 14; illustrative inputs. */
class GastricEmptyingInputTest {
    private fun at(minutes: Long) = QUEUE_START_MS + minutes * MINUTE_MS

    private fun inputOf(meal: MealRecord, glucose: GlucoseAtMeal? = null) =
        GastricEmptying.inputOf(at(0), meal, glucose)

    private fun marked(texture: MealTexture?, sugarsShare: Double?, glucose: GlucoseAtMeal?, carbs: Double = 30.0) =
        inputOf(recordOf(carbs, 2.0, 5.0, texture, sugarsShare), glucose).components.single().rescue

    private fun sample(minutes: Long, mgDl: Double) =
        GlucoseSample(at(minutes), 0, GlucoseValue.fromMgDl(mgDl), GlucosePlausibilityStatus.OK)

    @Test
    fun componentsCarryTheirGramsTextureAndSugarsScaledByThePortion() {
        val meal = recordOf(20.0, 3.0, 4.0, MealTexture.LIQUID, 0.4).copy(portionFactor = 2.0)
        val input = inputOf(meal)
        assertEquals(at(0), input.timeMs)
        assertNull(input.durationMinutes)
        assertEquals(listOf(AbsorptionComponent(40.0, 6.0, 8.0, true, 0.4, false)), input.components)
    }

    @Test
    fun anUnknownTextureCountsAsNotLiquid() {
        assertEquals(false, inputOf(recordOf(20.0, 0.0, 0.0, null, 0.4)).components.single().liquid)
        assertEquals(false, inputOf(recordOf(20.0, 0.0, 0.0, MealTexture.SOFT, 0.4)).components.single().liquid)
        assertEquals(false, inputOf(recordOf(20.0, 0.0, 0.0, MealTexture.SOLID, 0.4)).components.single().liquid)
    }

    @Test
    fun aMealWithReportedCarbsIsOneComponentOfItsTotals() {
        val meal = recordOf(20.0, 3.0, 4.0, MealTexture.LIQUID, 0.9)
            .copy(reportedCarbsGrams = 50.0, portionFactor = 2.0)
        assertEquals(listOf(AbsorptionComponent(50.0, 6.0, 8.0, false, null, false)), inputOf(meal).components)
        val reported = MealRecord(
            text = "imported",
            components = emptyList(),
            reportedCarbsGrams = 40.0,
            reportedFatGrams = 10.0,
            reportedProteinGrams = 5.0,
        )
        assertEquals(listOf(AbsorptionComponent(40.0, 10.0, 5.0, false, null, false)), inputOf(reported).components)
    }

    @Test
    fun theMealDurationFlowsIntoTheInput() {
        val meal = recordOf(20.0, 0.0, 0.0, null, null)
        assertEquals(30.0, inputOf(meal.copy(duration = MealDuration.ABOUT_30)).durationMinutes)
        assertEquals(0.0, inputOf(meal.copy(duration = MealDuration.AT_ONCE)).durationMinutes)
    }

    @Test
    fun theLiquidSugarArmMarksALiquidOfAtLeast80PercentSugars() {
        assertEquals(true, marked(MealTexture.LIQUID, 0.8, null))
        assertEquals(false, marked(MealTexture.LIQUID, 0.79, null))
        assertEquals(false, marked(MealTexture.LIQUID, null, null))
        assertEquals(false, marked(MealTexture.SOFT, 1.0, null))
    }

    @Test
    fun theLowArmMarksCarbsLoggedBelow70WithTextureOrSugarsUnknown() {
        assertEquals(true, marked(null, 0.1, GlucoseAtMeal(69.0, null)))
        assertEquals(true, marked(MealTexture.SOLID, null, GlucoseAtMeal(60.0, null)))
        assertEquals(false, marked(null, 0.1, GlucoseAtMeal(70.0, null)))
    }

    @Test
    fun theFallArmMarksCarbsLoggedWhileGlucoseFallsFasterThan2PerMinute() {
        assertEquals(true, marked(null, null, GlucoseAtMeal(120.0, 2.1)))
        assertEquals(false, marked(null, null, GlucoseAtMeal(120.0, 2.0)))
        assertEquals(false, marked(null, null, GlucoseAtMeal(120.0, -3.0)))
    }

    @Test
    fun breadAt120WithUnknownTextureIsNotMarked() {
        assertEquals(false, marked(null, null, GlucoseAtMeal(120.0, null)))
    }

    @Test
    fun aKnownSolidWithKnownSugarsIsNotMarkedEvenInALow() {
        assertEquals(false, marked(MealTexture.SOLID, 0.1, GlucoseAtMeal(60.0, 3.0)))
    }

    @Test
    fun noGlucoseMarksNothingByGlucose() {
        assertEquals(false, marked(null, null, null))
    }

    @Test
    fun aComponentWithoutCarbsIsNeverMarked() {
        assertEquals(false, marked(null, null, GlucoseAtMeal(50.0, null), carbs = 0.0))
        assertEquals(false, marked(MealTexture.LIQUID, 1.0, null, carbs = 0.0))
    }

    @Test
    fun theGlucoseIsTheNewestReadingWithinTenMinutesBefore() {
        val readings = listOf(sample(-30, 150.0), sample(-8, 90.0), sample(-3, 85.0))
        assertEquals(85.0, GlucoseAtMeal.of(at(0), readings)?.mgDl)
        assertEquals(84.0, GlucoseAtMeal.of(at(0), listOf(sample(0, 84.0)))?.mgDl, "at the meal time")
        assertNull(GlucoseAtMeal.of(at(0), listOf(sample(-11, 60.0))), "older than ten minutes")
        assertNull(GlucoseAtMeal.of(at(0), emptyList()), "no reading")
    }

    @Test
    fun aReadingAfterTheMealTimeIsIgnored() {
        assertNull(GlucoseAtMeal.of(at(0), listOf(sample(1, 55.0))))
        assertEquals(100.0, GlucoseAtMeal.of(at(0), listOf(sample(2, 55.0), sample(-2, 100.0)))?.mgDl)
    }

    @Test
    fun theFallIsAgainstTheReadingNearest15MinutesBeforeWithin10To20() {
        assertEquals(2.0, GlucoseAtMeal.of(at(0), listOf(sample(-17, 110.0), sample(-2, 80.0)))?.fallMgDlPerMin)
        val nearest = listOf(sample(-12, 200.0), sample(-18, 112.0), sample(-2, 80.0), sample(-21, 300.0))
        assertEquals(2.0, GlucoseAtMeal.of(at(0), nearest)?.fallMgDlPerMin)
        assertEquals(-1.0, GlucoseAtMeal.of(at(0), listOf(sample(-10, 90.0), sample(0, 100.0)))?.fallMgDlPerMin)
        assertEquals(-0.5, GlucoseAtMeal.of(at(0), listOf(sample(-20, 90.0), sample(0, 100.0)))?.fallMgDlPerMin)
        val tooOld = GlucoseAtMeal.of(at(0), listOf(sample(-23, 120.0), sample(-2, 80.0)))
        assertEquals(GlucoseAtMeal(80.0, null), tooOld)
        val tooRecent = GlucoseAtMeal.of(at(0), listOf(sample(-11, 120.0), sample(-2, 80.0)))
        assertEquals(GlucoseAtMeal(80.0, null), tooRecent)
    }
}
