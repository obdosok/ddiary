package com.ddiary.model

import com.ddiary.model.QueueItems.beer05
import com.ddiary.model.QueueItems.buckwheat20
import com.ddiary.model.QueueItems.buckwheat200
import com.ddiary.model.QueueItems.buckwheat62
import com.ddiary.model.QueueItems.cutlet100
import com.ddiary.model.QueueItems.dextrose15Rescue
import com.ddiary.model.QueueItems.whiteBun
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The rules of spec 0011 Behavior 14 beyond the reference rows; illustrative inputs only. */
class GastricEmptyingTest {
    private val exact = 1e-6

    private fun at(minutes: Long) = QUEUE_START_MS + minutes * MINUTE_MS

    private fun assertSame(expected: List<Double>, actual: List<Double>, label: String) =
        expected.zip(actual).forEach { (want, got) -> assertEquals(want, got, exact, "$label: $actual") }

    @Test
    fun theVersionIsMealAbsorption3() {
        assertEquals(ModelVersion("meal-absorption", 3), GastricEmptying.version)
    }

    @Test
    fun aMealAfterTheStomachIsEmptyOpensANewClusterWithAFreshLag() {
        val appearance = appearanceOf(queueMeal(0, buckwheat20), queueMeal(120, buckwheat20))
        assertSame(singleQuantiles(buckwheat20), appearance.quantiles(0, at(0)), "first")
        assertSame(singleQuantiles(buckwheat20), appearance.quantiles(1, at(120)), "second")
    }

    @Test
    fun aMealJoiningAnOpenClusterDoesNotRestartTheLag() {
        val joined = appearanceOf(queueMeal(0, buckwheat20), queueMeal(60, buckwheat20)).quantiles(1, at(60))
        assertTrue(joined[1] < singleHalf(buckwheat20) - 10.0, "lag counted from the first bite: $joined")
    }

    @Test
    fun mealsAtTheSameTimeAreOneCluster() {
        val asTwo = appearanceOf(queueMeal(0, buckwheat200), queueMeal(0, cutlet100))
        val asOne = appearanceOf(queueMeal(0, buckwheat200, cutlet100))
        for (minutes in 0L..QUEUE_END_MINUTES step 7) {
            assertEquals(asOne.onBoardAt(at(minutes)), asTwo.onBoardAt(at(minutes)), exact, "at $minutes min")
        }
    }

    @Test
    fun aMealNeverJoinsARescueCluster() {
        val appearance = appearanceOf(queueMeal(0, dextrose15Rescue), queueMeal(5, whiteBun))
        assertSame(singleQuantiles(dextrose15Rescue), appearance.quantiles(0, at(0)), "rescue")
        assertSame(singleQuantiles(whiteBun), appearance.quantiles(1, at(5)), "bun after the rescue")
    }

    @Test
    fun aRescueComponentOpensItsOwnClusterBesideAnOpenMeal() {
        val appearance = appearanceOf(queueMeal(0, buckwheat62), queueMeal(20, dextrose15Rescue))
        assertSame(singleQuantiles(dextrose15Rescue), appearance.quantiles(1, at(20)), "rescue")
        assertSame(singleQuantiles(buckwheat62), appearance.quantiles(0, at(0)), "meal")
    }

    @Test
    fun aMealOverThirtyMinutesStartsLaterWithTheSameTotal() {
        // The liquid phases need 24 (beer) and 29 min (buckwheat) at R_L anyway, so 30 min of eating moves them little.
        listOf(beer05 to 2.0, buckwheat62 to 0.0).forEach { (item, atLeast) ->
            val atOnce = appearanceOf(queueMeal(0, item))
            val slowly = appearanceOf(queueMeal(0, item, durationMinutes = 30.0))
            val fast = atOnce.quantiles(0, at(0))
            val spread = slowly.quantiles(0, at(0))
            assertTrue(spread[0] > fast[0], "$item later start: $spread against $fast")
            assertTrue(spread[1] > fast[1] + atLeast, "$item later half: $spread against $fast")
            fast.zip(spread).forEach { (f, s) -> assertTrue(s in f..f + 30.0, "$item: $spread against $fast") }
            assertEquals(item.carbs, slowly.onBoardAt(at(0)), exact, "all carbs on board at the start")
            assertEquals(atOnce.onBoardAt(at(QUEUE_END_MINUTES)), slowly.onBoardAt(at(QUEUE_END_MINUTES)), 0.05)
        }
    }

    @Test
    fun knowingTheTextureOrTheSugarsShareNeverMakesAMealSlower() {
        val items = listOf(
            QueueItems.dextrose6, QueueItems.iceCream100, QueueItems.chocolate50, beer05, QueueItems.soup300,
            QueueItems.cake80, whiteBun, QueueItems.spaghetti130, buckwheat200, cutlet100, QueueItems.bun60,
            QueueItems.dinnerBuckwheatCutlet, buckwheat20, buckwheat62, QueueItems.buckwheatCutlets767,
            QueueItems.pancakes, QueueItems.pizza300, QueueItems.pancakesCheeseHam,
            QueueItems.spaghettiBolognese350,
        )
        items.forEach { item ->
            val known = singleQuantiles(item)
            val unknown = singleQuantiles(item.copy(liquid = false, sugarsShare = null))
            known.zip(unknown).forEach { (k, u) -> assertTrue(k <= u + 1.0, "$item: $known against $unknown") }
        }
    }

    @Test
    fun anUnknownSugarsShareCountsAsZero() {
        assertSame(
            singleQuantiles(whiteBun.copy(sugarsShare = 0.0)),
            singleQuantiles(whiteBun.copy(sugarsShare = null)),
            "unknown sugars",
        )
    }

    @Test
    fun fatActsOnlyThroughThePoolKcal() {
        val fatty = buckwheat62.copy(fat = 30.0)
        assertTrue(singleHalf(fatty) > singleHalf(buckwheat62) + 10.0, "more pool kcal is slower")
        val sameKcalAsProtein = buckwheat62.copy(fat = 0.0, protein = buckwheat62.protein + 30.0 * 9.0 / 4.0)
        assertSame(singleQuantiles(fatty), singleQuantiles(sameKcalAsProtein), "fat counts as its kcal only")
        assertSame(singleQuantiles(beer05), singleQuantiles(beer05.copy(fat = 30.0)), "dissolved carbs not slowed")
    }

    @Test
    fun absorbedPlusOnBoardIsTheCarbsEatenAtEveryStepAndNothingIsNegative() {
        val scenarios = listOf(
            appearanceOf(queueMeal(0, buckwheat200, cutlet100), queueMeal(45, QueueItems.iceCream100)),
            appearanceOf(queueMeal(0, buckwheat62, durationMinutes = 45.0), queueMeal(30, dextrose15Rescue)),
            appearanceOf(queueMeal(0, beer05), queueMeal(200, QueueItems.pizza300)),
        )
        val eaten = listOf(70.0, 77.0, 108.0)
        scenarios.zip(eaten).forEach { (appearance, total) ->
            var absorbed = 0.0
            for (minute in 0L until QUEUE_END_MINUTES) {
                val onBoard = appearance.onBoardAt(at(minute))
                assertEquals(total, absorbed + onBoard, 1e-9, "at $minute min")
                assertTrue(onBoard >= 0.0 && onBoard <= total + 1e-9, "on board $onBoard at $minute min")
                val rate = appearance.rateAt(at(minute) + MINUTE_MS / 2)
                assertTrue(rate >= 0.0, "rate $rate at $minute min")
                absorbed += rate
            }
        }
    }

    @Test
    fun everythingIsAbsorbedInTheEnd() {
        val appearance = GastricEmptying.appearanceOf(listOf(queueMeal(0, QueueItems.pizza300)), at(24 * 60))
        assertTrue(appearance.onBoardAt(at(24 * 60)) < 0.01 * QueueItems.pizza300.carbs)
        assertEquals(0.0, appearance.rateAt(at(24 * 60 + 1)), "no rate after the end")
        assertEquals(0.0, appearance.rateAt(at(-1)), "no rate before the first meal")
        assertEquals(QueueItems.pizza300.carbs, appearance.onBoardAt(at(-1)), exact, "a later meal is on board")
    }

    @Test
    fun theHalfAbsorbedTimePerMeal() {
        val appearance = appearanceOf(queueMeal(0, buckwheat62), queueMeal(10, QueueItem(0.0, 0.0, 0.0, false, null)))
        val half = requireNotNull(appearance.halfAbsorbedAtMs[0])
        assertEquals(93.0, (half - at(0)) / MINUTE_MS.toDouble(), 2.0)
        assertNull(appearance.halfAbsorbedAtMs[1], "a meal without carbs has no half time")
    }

    @Test
    fun eachCoefficientMovesTheTimingTheExpectedWay() {
        val priors = GastricEmptyingCoefficients.PRIORS
        assertEquals(GastricEmptyingCoefficients(120.0, 180.0, 30.0), priors)
        assertTrue(singleHalf(buckwheat62, priors.copy(poolKcalPerHour = 60.0)) > singleHalf(buckwheat62) + 10.0)
        assertTrue(singleHalf(beer05, priors.copy(liquidKcalPerHour = 90.0)) > singleHalf(beer05) + 5.0)
        assertTrue(singleHalf(buckwheat62, priors.copy(lagMinutes = 60.0)) > singleHalf(buckwheat62) + 10.0)
        assertTrue(singleHalf(buckwheat62, priors.copy(lagMinutes = 0.0)) < singleHalf(buckwheat62) - 10.0)
    }

    @Test
    fun invalidInputsAreRejected() {
        assertFailsWith<IllegalArgumentException> { AbsorptionComponent(-1.0, 0.0, 0.0, false, null, false) }
        assertFailsWith<IllegalArgumentException> { AbsorptionComponent(1.0, Double.NaN, 0.0, false, null, false) }
        assertFailsWith<IllegalArgumentException> { AbsorptionComponent(1.0, 0.0, 0.0, false, 1.5, false) }
        assertFailsWith<IllegalArgumentException> { AbsorptionMeal(0L, -1.0, emptyList()) }
        assertFailsWith<IllegalArgumentException> { GastricEmptyingCoefficients(0.0, 180.0, 30.0) }
        assertFailsWith<IllegalArgumentException> { GastricEmptyingCoefficients(120.0, -1.0, 30.0) }
        assertFailsWith<IllegalArgumentException> { GastricEmptyingCoefficients(120.0, 180.0, -1.0) }
        assertFailsWith<IllegalArgumentException> { GlucoseAtMeal(0.0, null) }
        assertFailsWith<IllegalArgumentException> {
            GastricEmptying.appearanceOf(listOf(queueMeal(10, buckwheat20)), at(5))
        }
    }

    @Test
    fun noMealsIsNoAppearance() {
        val appearance = GastricEmptying.appearanceOf(emptyList(), at(10))
        assertEquals(0.0, appearance.rateAt(at(5)))
        assertEquals(0.0, appearance.onBoardAt(at(5)))
        assertTrue(appearance.halfAbsorbedAtMs.isEmpty())
    }
}
