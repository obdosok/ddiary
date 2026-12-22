package com.ddiary.model

import com.ddiary.model.QueueItems.beer05
import com.ddiary.model.QueueItems.buckwheat20
import com.ddiary.model.QueueItems.buckwheat200
import com.ddiary.model.QueueItems.buckwheat62
import com.ddiary.model.QueueItems.buckwheatCutlets767
import com.ddiary.model.QueueItems.bun60
import com.ddiary.model.QueueItems.cake80
import com.ddiary.model.QueueItems.chocolate50
import com.ddiary.model.QueueItems.cutlet100
import com.ddiary.model.QueueItems.dextrose15Rescue
import com.ddiary.model.QueueItems.dextrose6
import com.ddiary.model.QueueItems.dinnerBuckwheatCutlet
import com.ddiary.model.QueueItems.iceCream100
import com.ddiary.model.QueueItems.pancakes
import com.ddiary.model.QueueItems.pancakesCheeseHam
import com.ddiary.model.QueueItems.pizza300
import com.ddiary.model.QueueItems.ref4Fast
import com.ddiary.model.QueueItems.ref4Slow
import com.ddiary.model.QueueItems.soup300
import com.ddiary.model.QueueItems.spaghetti130
import com.ddiary.model.QueueItems.spaghettiBolognese350
import com.ddiary.model.QueueItems.whiteBun
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every reference row of spec 0011 Behavior 14 (case script, 0.1 min steps) within ±2 min at the 1 min step. */
class GastricEmptyingCasesTest {
    private val tolerance = 2.0

    private fun assertMinutes(expected: List<Double>, actual: List<Double>, label: String) {
        assertEquals(expected.size, actual.size, label)
        expected.zip(actual).forEach { (want, got) -> assertEquals(want, got, tolerance, "$label: $actual") }
    }

    private fun unknownTexture(item: QueueItem) = item.copy(liquid = false)

    @Test
    fun theTestCaseTableHalfAbsorbedTimes() {
        val rows = listOf(
            "dextrose 15 g rescue" to (dextrose15Rescue to 18.0),
            "dextrose 6 g" to (dextrose6 to 11.0),
            "dextrose 6 g, texture unknown" to (unknownTexture(dextrose6) to 11.0),
            "beer" to (beer05 to 32.0),
            "beer, texture unknown" to (unknownTexture(beer05) to 50.0),
            "buckwheat 20 g" to (buckwheat20 to 64.0),
            "buckwheat 62 g" to (buckwheat62 to 93.0),
            "buckwheat with cutlets 767 kcal" to (buckwheatCutlets767 to 146.0),
            "pancakes with butter" to (pancakes to 110.0),
            "ice cream" to (iceCream100 to 25.0),
            "ice cream as liquid" to (iceCream100.copy(liquid = true) to 25.0),
            "milk chocolate" to (chocolate50 to 30.0),
            "[4] fast meal" to (ref4Fast to 120.0),
            "[4] slower meal" to (ref4Slow to 147.0),
        )
        rows.forEach { (label, row) -> assertEquals(row.second, singleHalf(row.first), tolerance, label) }
    }

    @Test
    fun theAmountDecidesTheTime() {
        assertMinutes(listOf(10.0, 64.0, 120.0), singleQuantiles(buckwheat20), "buckwheat 20 g")
        assertEquals(93.0, singleHalf(buckwheat62), tolerance, "buckwheat 62 g")
    }

    @Test
    fun iceCreamAfterBuckwheatWithACutletIsAsFastAsAloneAndTheWholeMealHalfAt81() {
        val appearance = appearanceOf(queueMeal(0, buckwheat200, cutlet100), queueMeal(45, iceCream100))
        assertMinutes(listOf(6.0, 25.0, 46.0), appearance.quantiles(1, QUEUE_START_MS + 45 * MINUTE_MS), "ice cream")
        assertMinutes(listOf(6.0, 25.0, 46.0), singleQuantiles(iceCream100), "ice cream alone")
        val total = buckwheat200.carbs + cutlet100.carbs + iceCream100.carbs
        assertEquals(81.0, minutesToOnBoard(appearance, total / 2.0), tolerance, "whole meal")
    }

    @Test
    fun theSequenceTable() {
        val soupThenBuckwheat = appearanceOf(queueMeal(0, soup300), queueMeal(15, buckwheat200))
        assertMinutes(listOf(15.0, 86.0, 172.0), soupThenBuckwheat.quantiles(1, at(15)), "buckwheat after soup")
        assertMinutes(listOf(14.0, 79.0, 142.0), singleQuantiles(buckwheat200), "buckwheat alone")

        val buckwheatThenBun = appearanceOf(queueMeal(0, buckwheat200), queueMeal(30, bun60))
        assertMinutes(listOf(11.0, 71.0, 157.0), buckwheatThenBun.quantiles(1, at(30)), "bun after buckwheat")
        assertMinutes(listOf(12.0, 74.0, 130.0), singleQuantiles(bun60), "bun alone")
        assertEquals(100.0, buckwheatThenBun.quantiles(0, at(0))[1], tolerance, "buckwheat before the bun")

        val dinnerThenBeer = appearanceOf(queueMeal(0, dinnerBuckwheatCutlet), queueMeal(60, beer05))
        assertMinutes(listOf(8.0, 32.0, 76.0), dinnerThenBeer.quantiles(1, at(60)), "beer after dinner")
        assertMinutes(listOf(8.0, 32.0, 76.0), singleQuantiles(beer05), "beer alone")
    }

    @Test
    fun theSingleFoodsOfTheNotModelledList() {
        assertMinutes(listOf(12.0, 46.0, 119.0), singleQuantiles(cake80), "cake")
        assertMinutes(listOf(13.0, 76.0, 135.0), singleQuantiles(whiteBun), "white bun")
        assertMinutes(listOf(14.0, 78.0, 139.0), singleQuantiles(spaghetti130), "spaghetti")
    }

    @Test
    fun theLongMealTable() {
        assertMinutes(listOf(22.0, 142.0, 336.0), singleQuantiles(pizza300), "pizza")
        assertMinutes(listOf(18.0, 128.0, 293.0), singleQuantiles(pancakesCheeseHam), "pancakes, cheese and ham")
        assertMinutes(listOf(20.0, 124.0, 272.0), singleQuantiles(spaghettiBolognese350), "spaghetti bolognese")
    }

    @Test
    fun d407DextroseDuringALowAfterADinnerComesOutAsDextroseAlone() {
        val dinner = GastricEmptying.inputOf(at(0), buckwheatWithCutlets(), glucose = null)
        val dextrose = GastricEmptying.inputOf(at(90), dextroseUnknownTexture(), GlucoseAtMeal(65.0, null))
        assertEquals(true, dextrose.components.single().rescue)
        val appearance = GastricEmptying.appearanceOf(listOf(dinner, dextrose), at(QUEUE_END_MINUTES))
        assertMinutes(singleQuantiles(dextrose15Rescue), appearance.quantiles(1, at(90)), "dextrose after dinner")
        assertMinutes(listOf(5.0, 18.0, 34.0), appearance.quantiles(1, at(90)), "dextrose against the table")
    }

    private fun at(minutes: Long) = QUEUE_START_MS + minutes * MINUTE_MS

    private fun minutesToOnBoard(appearance: CarbAppearance, grams: Double): Double {
        var low = 0.0
        var high = QUEUE_END_MINUTES.toDouble()
        repeat(40) {
            val middle = (low + high) / 2.0
            val onBoard = appearance.onBoardAt(QUEUE_START_MS + (middle * MINUTE_MS).toLong())
            if (onBoard > grams) low = middle else high = middle
        }
        return (low + high) / 2.0
    }
}
