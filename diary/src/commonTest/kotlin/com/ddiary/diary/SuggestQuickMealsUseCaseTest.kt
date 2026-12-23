package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class SuggestQuickMealsUseCaseTest {
    private val meals = FakeMealRepository()
    private val favourites = FakeFavouriteRepository()
    private val now = 20L * 86_400_000L + 12 * HOUR
    private val clock = FakeClock(now)
    private val useCase = SuggestQuickMealsUseCase(favourites, meals, clock)

    @Test
    fun mealsEatenAtLeastTwiceInsideTwoHoursRankByCountThenRecencyWithTheCountInTheRow() = runTest {
        meals.emitMeals(
            listOf(
                meal("a1", "Oats", now - DAY + HOUR),
                meal("a2", "Oats", now - 4 * DAY + HOUR),
                meal("b1", "Soup", now - 2 * DAY - HOUR),
                meal("b2", "Soup", now - 3 * DAY + 2 * HOUR),
                meal("b3", "Soup", now - 5 * DAY),
                meal("c1", "Rice", now - DAY + 2 * HOUR),
                meal("c2", "Rice", now - 5 * DAY),
                meal("far", "Pizza", now - DAY + 3 * HOUR),
            ),
        )

        val rows = useCase.observe().first()

        assertEquals(listOf("Soup", "Rice", "Oats", "Pizza"), rows.map { it.name })
        assertEquals(listOf(3, 2, 2, 0), rows.map { it.usualCount })
    }

    @Test
    fun aMealEatenOnceInTheWindowIsNotUsualButTheNewest() = runTest {
        meals.emitMeals(listOf(meal("a1", "Oats", now - DAY + HOUR)))

        val rows = useCase.observe().first()

        assertEquals(listOf(QuickMealReason.RECENT), rows.map { it.reason })
        assertEquals(0, rows.single().usualCount)
    }

    @Test
    fun atMostThreeUsualRowsAndTheNewestFillTheRest() = runTest {
        meals.emitMeals(
            (1..4).flatMap { n ->
                listOf(meal("u$n-1", "Usual $n", now - DAY + n * 1_000L), meal("u$n-2", "Usual $n", now - 2 * DAY))
            } + (1..3).map { manual("s$it", "Single $it", now - (3 + it) * DAY + SIX_HOURS) },
        )

        val rows = useCase.observe().first()

        assertEquals(5, rows.size)
        assertEquals(3, rows.count { it.reason == QuickMealReason.USUAL_TIME })
        assertEquals(listOf("Usual 4", "Usual 3", "Usual 2"), rows.take(3).map { it.name })
        assertEquals(listOf("Usual 1", "Single 1"), rows.drop(3).map { it.name })
    }

    @Test
    fun theWindowWrapsAcrossMidnightAndUsesEachMealsOwnOffset() = runTest {
        val late = FakeClock(20L * 86_400_000L + 23 * HOUR + 30 * 60_000L)
        val nearMidnight = SuggestQuickMealsUseCase(favourites, meals, late)
        meals.emitMeals(
            listOf(
                meal("early", "Snack", late.epochMs - DAY + 2 * HOUR),
                meal("early2", "Snack", late.epochMs - 2 * DAY + 2 * HOUR),
                meal("noon", "Lunch", late.epochMs - DAY - 11 * HOUR),
                // 17:00 UTC with offset +7h is 00:00 local the next day: inside the window of 23:30.
                meal("offset", "Tea", late.epochMs - 6 * HOUR - 30 * 60_000L, offsetSeconds = 7 * 3_600),
                meal("offset2", "Tea", late.epochMs - DAY - 6 * HOUR - 30 * 60_000L, offsetSeconds = 7 * 3_600),
            ),
        )

        assertEquals(listOf("Tea", "Snack", "Lunch"), nearMidnight.observe().first().map { it.name })
    }

    @Test
    fun mealsOlderThanThirtyDaysDoNotCount() = runTest {
        meals.emitMeals(
            listOf(
                meal("old", "Oats", now - 31 * DAY),
                meal("old2", "Oats", now - 32 * DAY),
                meal("new", "Eggs", now - 29 * DAY),
                meal("new2", "Eggs", now - 28 * DAY),
            ),
        )

        val rows = useCase.observe().first()

        assertEquals(listOf("Eggs", "Oats"), rows.map { it.name })
        assertEquals(listOf(QuickMealReason.USUAL_TIME, QuickMealReason.RECENT), rows.map { it.reason })
    }

    @Test
    fun favouritesComeFirstInTheirOrderAndAreNotRepeatedAsPastMeals() = runTest {
        favourites.save("f1", favourite("Oats", pinnedAt = 1))
        favourites.save("f2", favourite("Bread", pinnedAt = 2))
        meals.emitMeals(listOf(meal("a", "oats", now - DAY), meal("b", "Soup", now - DAY)))

        val chips = useCase.observe().first()

        assertEquals(listOf("Bread", "Oats", "Soup"), chips.map { it.name })
        assertEquals(listOf(true, true, false), chips.map { it.reason == QuickMealReason.FAVOURITE })
        assertEquals(1.0, chips.first().carbsGrams)
    }

    @Test
    fun anImportedMealWithoutComponentsKeepsItsReportedCarbsAndAMealWithoutCarbsHasNone() = runTest {
        meals.emitMeals(
            listOf(imported("i", "Pasta", now - DAY, carbs = 40.0), imported("n", "Mystery", now - DAY, null)),
        )

        val byName = useCase.observe().first().associateBy { it.name }

        assertEquals(40.0, byName.getValue("Pasta").carbsGrams)
        assertNull(byName.getValue("Mystery").carbsGrams)
        assertTrue(byName.getValue("Pasta").draft.components.isNotEmpty())
    }

    @Test
    fun theListIsFavouritesThenUsualAtThisTimeThenTheNewestWithAReasonEach() = runTest {
        favourites.save("f1", favourite("Bread", pinnedAt = 1))
        meals.emitMeals(
            listOf(
                manual("usual", "Oats", now - DAY + HOUR),
                manual("usual2", "Oats", now - 2 * DAY + HOUR),
                manual("new", "Soup", now - 2 * DAY + SIX_HOURS),
                manual("old", "Rice", now - 3 * DAY + SIX_HOURS),
            ),
        )

        val rows = useCase.observe().first()

        assertEquals(listOf("Bread", "Oats", "Soup", "Rice"), rows.map { it.name })
        val reasons = listOf(
            QuickMealReason.FAVOURITE,
            QuickMealReason.USUAL_TIME,
            QuickMealReason.RECENT,
            QuickMealReason.RECENT,
        )
        assertEquals(reasons, rows.map { it.reason })
        assertEquals(2, rows[1].usualCount)
        assertNull(rows.first().eventTime)
        assertEquals(now - 2 * DAY + SIX_HOURS, rows[2].eventTime?.utcEpochMs)
    }

    @Test
    fun atMostTwoFavouritesShowWhenOtherRowsFillTheList() = runTest {
        (1..3).forEach { favourites.save("f$it", favourite("Fav $it", pinnedAt = it.toLong())) }
        meals.emitMeals((1..4).map { manual("m$it", "Meal $it", now - it * DAY + SIX_HOURS) })

        val rows = useCase.observe().first()

        assertEquals(5, rows.size)
        assertEquals(2, rows.count { it.reason == QuickMealReason.FAVOURITE })
    }

    @Test
    fun moreFavouritesShowWhenFewerOtherRowsExist() = runTest {
        (1..4).forEach { favourites.save("f$it", favourite("Fav $it", pinnedAt = it.toLong())) }
        meals.emitMeals(listOf(manual("m1", "Meal 1", now - DAY + SIX_HOURS)))

        val rows = useCase.observe().first()

        assertEquals(5, rows.size)
        assertEquals(4, rows.count { it.reason == QuickMealReason.FAVOURITE })
    }

    @Test
    fun aMealAppearsOnceAcrossGroupsAndAFavouriteIsNotRepeatedAsAPastMeal() = runTest {
        favourites.save("f1", favourite("Oats", pinnedAt = 1))
        meals.emitMeals(
            listOf(
                manual("a1", "Oats", now - DAY + HOUR),
                manual("b1", "Soup", now - DAY + HOUR),
                manual("b2", " soup ", now - 2 * DAY + SIX_HOURS),
            ),
        )

        assertEquals(listOf("Oats", "Soup"), useCase.observe().first().map { it.name })
    }

    @Test
    fun aSingleComponentMealIsEligibleAndSameTextWithOtherComponentsStaysDistinct() = runTest {
        meals.emitMeals(
            listOf(
                manual("a", "Lunch", now - 2 * DAY + SIX_HOURS, "Rice"),
                manual("b", "Lunch", now - DAY + SIX_HOURS, "Pasta").withCarbsPerGram(0.3),
            ),
        )

        assertEquals(listOf("Lunch", "Lunch"), useCase.observe().first().map { it.name })
    }

    @Test
    fun pastRowsWithTheSameNameAndWholeCarbsAreOneNewestRowWithTheirCountsAddedUp() = runTest {
        meals.emitMeals(
            listOf(
                manual("a1", "Lunch", now - DAY, "Rice"),
                manual("a2", "Lunch", now - 2 * DAY, "Rice"),
                manual("b1", " lunch ", now - 3 * DAY, "Pasta").withCarbsPerGram(0.012),
                manual("b2", "LUNCH", now - 4 * DAY, "Pasta"),
            ),
        )

        val row = useCase.observe().first().single()

        assertEquals("Lunch", row.name)
        assertEquals("Rice", row.draft.components.single().name)
        assertEquals(4, row.usualCount)
        assertEquals(QuickMealReason.USUAL_TIME, row.reason)
    }

    @Test
    fun rowsWithoutCarbsAreTwinsOfEachOtherButNotOfARowWithCarbs() = runTest {
        meals.emitMeals(
            listOf(
                imported("a", "Soup", now - DAY + SIX_HOURS, carbs = null),
                imported("b", "soup", now - 2 * DAY + SIX_HOURS, carbs = null),
                manual("c", "Soup", now - 3 * DAY + SIX_HOURS).withCarbsPerGram(0.0),
            ),
        )

        assertEquals(listOf(null, 0.0), useCase.observe().first().map { it.carbsGrams })
    }

    @Test
    fun atMostFiveRowsAndRepeatsDoNotCrowdOutOlderDistinctMeals() = runTest {
        meals.emitMeals(
            (1..30).map { manual("r$it", "Oats", now - DAY + SIX_HOURS + it * 1_000L) } +
                (1..6).map { manual("o$it", "Meal $it", now - (3 + it) * DAY + SIX_HOURS) },
        )

        assertEquals(
            listOf("Oats", "Meal 1", "Meal 2", "Meal 3", "Meal 4"),
            useCase.observe().first().map { it.name },
        )
    }

    @Test
    fun theNewestGroupIsNotLimitedToThirtyDays() = runTest {
        meals.emitMeals(listOf(manual("old", "Oats", now - 90 * DAY), imported("nameless", "", now - DAY, carbs = 5.0)))

        val rows = useCase.observe().first()

        assertEquals(listOf("Oats"), rows.map { it.name })
        assertEquals(listOf(QuickMealReason.RECENT), rows.map { it.reason })
    }

    @Test
    fun aTitleOnlyManualMealIsARepeatRowWithoutCarbsAndItsDraftHasNoComponents() = runTest {
        val titleOnly = MealReading(
            id = "t",
            meal = MealRecord(text = "Mystery stew", components = emptyList()),
            eventTime = EventTime(now - DAY, 0),
            externalId = null,
            updatedAtMs = now - DAY,
        )
        meals.emitMeals(listOf(titleOnly, imported("n", "Imported soup", now - 2 * DAY, null)))

        val rows = useCase.observe().first()

        assertEquals(listOf("Mystery stew", "Imported soup"), rows.map { it.name })
        assertEquals(listOf(null, null), rows.map { it.carbsGrams })
        assertEquals("Mystery stew", rows.first().draft.text)
        assertTrue(rows.all { it.draft.components.isEmpty() })
    }

    @Test
    fun aZeroComponentFavouriteRowHasNullCarbsNeverZeroGrams() = runTest {
        favourites.save(
            "f1",
            Favourite(kind = FavouriteKind.MEAL, name = "Stew", components = emptyList(), pinnedAtMs = 1),
        )

        val row = useCase.observe().first().single()

        assertNull(row.carbsGrams)
        assertEquals(QuickMealReason.FAVOURITE, row.reason)
    }

    @Test
    fun pastMealAndFavouriteRowDraftsCarryTheFactorInTheAmountsAndShowTheSameCarbs() = runTest {
        for (factor in listOf(2.0, 0.75)) {
            val past = meal("a1", "Oats", now - DAY).let { it.copy(meal = it.meal.copy(portionFactor = factor)) }
            val pinned = favourite("Porridge", pinnedAt = 1).copy(portionFactor = factor)
            meals.emitMeals(listOf(past))
            favourites.save("f1", pinned)
            val item = pinned.components.single()

            val rows = useCase.observe().first()

            assertEquals(listOf(QuickMealReason.FAVOURITE, QuickMealReason.RECENT), rows.map { it.reason })
            for (row in rows) {
                val component = row.draft.components.single()
                assertEquals(item.unitCount * factor, component.unitCount)
                assertEquals(item.totalMacros.carbsGrams * factor, row.carbsGrams)
                assertEquals(row.carbsGrams, component.unitCount * component.carbsGramsPerUnit!!)
                val protein = component.unitCount * component.proteinGramsPerUnit!!
                val fat = component.unitCount * component.fatGramsPerUnit!!
                assertEquals(item.totalMacros.proteinGrams * factor, protein)
                assertEquals(item.totalMacros.fatGrams * factor, fat)
            }
        }
    }

    @Test
    fun chipNameIsTheTextElseTheComponentNames() {
        assertEquals("Oats", manual("a", " Oats ", 1).chipName())
        val unnamed = MealReading(
            id = "u",
            meal = MealRecord(text = "", components = listOf(component("Rice"), component("Beans"))),
            eventTime = EventTime(1, 0),
            externalId = null,
            updatedAtMs = 1,
        )
        assertEquals("Rice, Beans", unnamed.chipName())
    }

    private fun manual(id: String, text: String, at: Long, componentName: String = "Item"): MealReading =
        MealReading(
            id = id,
            meal = MealRecord(text = text, components = listOf(component(componentName))),
            eventTime = EventTime(at, 0),
            externalId = null,
            updatedAtMs = at,
        )

    private fun MealReading.withCarbsPerGram(carbs: Double) = copy(
        meal = meal.copy(
            components = meal.components.map { it.copy(macrosPerUnit = it.macrosPerUnit.copy(carbsGrams = carbs)) },
        ),
    )

    private fun favourite(name: String, pinnedAt: Long) = Favourite(
        kind = FavouriteKind.MEAL,
        name = name,
        components = listOf(component("Item")),
        pinnedAtMs = pinnedAt,
    )

    private fun meal(id: String, text: String, at: Long, offsetSeconds: Int = 0) = MealReading(
        id = id,
        meal = MealRecord(text = text, components = listOf(component(text))),
        eventTime = EventTime(at, offsetSeconds),
        externalId = null,
        updatedAtMs = at,
    )

    private fun imported(id: String, text: String, at: Long, carbs: Double?) = MealReading(
        id = id,
        meal = MealRecord(
            text = text,
            components = emptyList(),
            reportedCarbsGrams = carbs,
            source = com.ddiary.domain.SourceId.LOCAL_COMPANION,
        ),
        eventTime = EventTime(at, 0),
        externalId = "ext-$id",
        updatedAtMs = at,
    )

    private fun component(name: String) = MealComponent(
        name = name,
        naturalUnit = NaturalUnit.G,
        unitCount = 100.0,
        macrosPerUnit = Macronutrients(carbsGrams = 0.01, proteinGrams = 0.0, fatGrams = 0.0),
    )

    private companion object {
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR
        const val SIX_HOURS = 6 * HOUR
    }
}
