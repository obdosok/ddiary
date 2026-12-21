package com.ddiary.model

import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ModelSnapshotMealsTest {
    private val minute = 60_000L
    private val hour = 60 * minute
    private val now = 20 * 24 * hour + 10 * hour
    private val tolerance = 1e-9

    private val meals = FakeMeals()
    private val glucose = FakeGlucose()
    private val service = ModelSnapshotService(
        FakeInsulinRange(), meals, glucose::between, FakeProfile(), RecordingLogger(), CountingIdGenerator(),
    )

    private suspend fun snapshot() = service.snapshotAt(now, 0)

    private fun expectedAppearance(vararg timed: Pair<Long, GlucoseAtMeal?>, record: MealRecord) =
        GastricEmptying.appearanceOf(
            timed.map { (time, atMeal) -> GastricEmptying.inputOf(time, record, atMeal) },
            now + 240 * minute,
        )

    @Test
    fun mealsAreReadEightHoursBackAndGlucoseOverTheSameWindowPlus25Minutes() = runTest {
        snapshot()
        assertEquals(listOf((now - 8 * hour) until (now + 1)), meals.requests)
        assertEquals(listOf((now - 8 * hour - 25 * minute) until (now + 1)), glucose.requests)
    }

    @Test
    fun aMealSevenHoursBackStillCountsAndOneBeyondEightHoursDoesNot() = runTest {
        meals.readings = listOf(mealReading(now - 8 * hour - 1, 100.0), mealReading(now - 7 * hour, 40.0))
        val record = mealReading(now, 40.0).meal
        val expected = expectedAppearance((now - 7 * hour) to null, record = record)
        assertEquals(expected.onBoardAt(now), snapshot().cobGrams, tolerance)
    }

    @Test
    fun cobIsTheCarbAppearanceOnBoardAtTheEvaluationTime() = runTest {
        meals.readings = listOf(mealReading(now - hour, 60.0), mealReading(now - 20 * minute, 30.0))
        val result = snapshot()
        assertEquals(result.carbAppearance.onBoardAt(now), result.cobGrams, tolerance)
        assertTrue(result.cobGrams > 0.0)
    }

    @Test
    fun theAppearanceIsSimulatedUntil240MinutesAfterTheEvaluationTime() = runTest {
        meals.readings = listOf(mealReading(now, 100.0))
        val appearance = snapshot().carbAppearance
        assertTrue(appearance.rateAt(now + 200 * minute) > 0.0)
        assertEquals(0.0, appearance.rateAt(now + 241 * minute), tolerance)
    }

    @Test
    fun withoutMealsTheAppearanceIsEmpty() = runTest {
        val result = snapshot()
        assertEquals(0.0, result.cobGrams, tolerance)
        assertEquals(0.0, result.carbAppearance.rateAt(now), tolerance)
        assertTrue(result.mealTimings.isEmpty())
    }

    private val cutletOnly = recordOf(0.0, 39.0, 42.0, MealTexture.SOLID, null)

    @Test
    fun aCarbFreeMealJoinsTheStomachPoolAndSlowsTheCarbMealBeforeIt() = runTest {
        val buckwheatTime = now - hour
        meals.readings = listOf(mealReading(buckwheatTime, buckwheatWithCutlets()))
        val alone = snapshot()
        meals.readings = listOf(
            mealReading(buckwheatTime, buckwheatWithCutlets()),
            mealReading(buckwheatTime + 5 * minute, cutletOnly),
        )
        val together = snapshot()
        assertTrue(checkNotNull(together.mealTimings.single().halfAbsorbedAtMs) >
            checkNotNull(alone.mealTimings.single().halfAbsorbedAtMs))
        assertTrue(together.cobGrams in alone.cobGrams..62.0)
    }

    @Test
    fun aCarbFreeMealHasNoMealTiming() = runTest {
        meals.readings = listOf(mealReading(now - hour, cutletOnly))
        val result = snapshot()
        assertTrue(result.mealTimings.isEmpty())
        assertEquals(0.0, result.cobGrams, tolerance)
    }

    // Unknown texture and sugars: only the detector's low-glucose arm can mark this meal as rescue carbs.
    private val dextrose = recordOf(15.0, 0.0, 0.0, null, null)
    private val dextroseTime = now - 20 * minute

    private fun expectedDextroseCob(glucoseAtMeal: GlucoseAtMeal?): Double =
        GastricEmptying.appearanceOf(
            listOf(GastricEmptying.inputOf(dextroseTime, dextrose, glucoseAtMeal)),
            now + 240 * minute,
        ).onBoardAt(now)

    @Test
    fun aLowGlucoseBeforeADextroseMealMakesItRescue() = runTest {
        meals.readings = listOf(mealReading(dextroseTime, dextrose))
        val without = snapshot().cobGrams
        glucose.readings = listOf(glucoseReading(dextroseTime - 2 * minute, 60.0))
        val rescue = snapshot().cobGrams
        assertEquals(expectedDextroseCob(GlucoseAtMeal(60.0, null)), rescue, tolerance)
        assertEquals(expectedDextroseCob(null), without, tolerance)
        assertTrue(rescue < without)
    }

    @Test
    fun aManualFingerstickAndALoSensorReadingCountAsGlucose() = runTest {
        meals.readings = listOf(mealReading(dextroseTime, dextrose))
        val expected = expectedDextroseCob(GlucoseAtMeal(60.0, null))
        glucose.readings = listOf(glucoseReading(dextroseTime - minute, 60.0, source = SourceId.MANUAL))
        assertEquals(expected, snapshot().cobGrams, tolerance)
        glucose.readings = listOf(glucoseReading(dextroseTime - minute, 60.0, GlucosePlausibilityStatus.LO))
        assertEquals(expected, snapshot().cobGrams, tolerance)
    }

    @Test
    fun anImplausibleReadingIsDroppedBeforeTheDetector() = runTest {
        meals.readings = listOf(mealReading(dextroseTime, dextrose))
        glucose.readings = listOf(glucoseReading(dextroseTime - minute, 40.0, GlucosePlausibilityStatus.IMPLAUSIBLE))
        assertEquals(expectedDextroseCob(null), snapshot().cobGrams, tolerance)
    }

    @Test
    fun mealTimingsCarryTimeFatProteinKcalAndHalfAbsorbedTime() = runTest {
        val cutlets = buckwheatWithCutlets()
        val mealTime = now - hour
        meals.readings = listOf(mealReading(mealTime, cutlets))
        val result = snapshot()
        val timing = result.mealTimings.single()
        assertEquals(mealTime, timing.timeMs)
        assertEquals(39.0 * 9.0 + 42.0 * 4.0, timing.fatProteinKcal, tolerance)
        val half = expectedAppearance(mealTime to null, record = cutlets).halfAbsorbedAtMs.single()
        assertEquals(half, timing.halfAbsorbedAtMs)
    }

    @Test
    fun aMealNotHalfAbsorbedByTheEndHasNoHalfTime() = runTest {
        meals.readings = listOf(mealReading(now, 1500.0))
        assertNull(snapshot().mealTimings.single().halfAbsorbedAtMs)
    }
}
