package com.ddiary.platform.watch

import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchTreatmentTest {
    private fun dose(
        ageMin: Long,
        units: Double = 4.0,
        category: InsulinCategory = InsulinCategory.BOLUS,
        airShot: Boolean = false,
    ) = InsulinRecord(
        id = "d$ageMin$category$airShot",
        insulinId = "i",
        category = category,
        dose = InsulinUnits(units),
        eventTime = EventTime(NOW - ageMin * MINUTE, 0),
        injectionSite = null,
        injectionSide = null,
        isAirShot = airShot,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = NOW,
    )

    private fun meal(ageMin: Long, carbs: Double?, text: String = "Pasta") = MealReading(
        id = "m$ageMin",
        meal = MealRecord(text = text, components = emptyList(), reportedCarbsGrams = carbs),
        eventTime = EventTime(NOW - ageMin * MINUTE, 0),
        externalId = null,
        updatedAtMs = NOW,
    )

    @Test
    fun noRecordsGiveNothing() {
        assertEquals(WatchTreatment.NONE, selectTreatment(emptyList(), emptyList(), NOW))
    }

    @Test
    fun newestBolusWithinTheWindowIsServed() {
        val picked = selectTreatment(listOf(dose(100, 2.0), dose(30, 5.5), dose(60, 1.0)), emptyList(), NOW)
        assertEquals(WatchBolus(5.5, NOW - 30 * MINUTE), picked.bolus)
    }

    @Test
    fun bolusAtTheLimitCountsAndOlderDoesNot() {
        assertEquals(NOW - 150 * MINUTE, selectTreatment(listOf(dose(150)), emptyList(), NOW).bolus?.timeMs)
        assertNull(selectTreatment(listOf(dose(151)), emptyList(), NOW).bolus)
    }

    @Test
    fun airShotAndBasalNeverCountEvenWhenNewerThanABolus() {
        val doses = listOf(
            dose(5, airShot = true),
            dose(10, category = InsulinCategory.BASAL, units = 20.0),
            dose(90, units = 3.0),
        )
        assertEquals(WatchBolus(3.0, NOW - 90 * MINUTE), selectTreatment(doses, emptyList(), NOW).bolus)
        assertNull(selectTreatment(doses.take(2), emptyList(), NOW).bolus)
    }

    @Test
    fun newestMealWithCarbsIsServedAsWholeGramsWithoutItsName() {
        val picked = selectTreatment(emptyList(), listOf(meal(120, 60.0), meal(20, 44.6, "Secret"), meal(5, 0.0)), NOW)
        assertEquals(WatchMeal("45 g", NOW - 20 * MINUTE), picked.meal)
    }

    @Test
    fun mealWithoutCarbsOrOlderThanThreeHoursIsSkipped() {
        assertNull(selectTreatment(emptyList(), listOf(meal(10, null), meal(10, 0.0)), NOW).meal)
        assertEquals(NOW - 180 * MINUTE, selectTreatment(emptyList(), listOf(meal(180, 30.0)), NOW).meal?.timeMs)
        assertNull(selectTreatment(emptyList(), listOf(meal(181, 30.0)), NOW).meal)
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
