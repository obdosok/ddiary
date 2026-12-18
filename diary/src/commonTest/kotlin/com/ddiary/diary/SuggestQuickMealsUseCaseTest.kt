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
    fun mealsInsideTwoHoursRankByHowOftenTheyWereEatenThenByRecency() = runTest {
        meals.emitMeals(
            listOf(
                meal("a1", "Oats", now - DAY + HOUR),
                meal("b1", "Soup", now - 2 * DAY - HOUR),
                meal("b2", "Soup", now - 3 * DAY + 2 * HOUR),
                meal("c1", "Rice", now - DAY - 2 * HOUR),
                meal("far", "Pizza", now - DAY + 3 * HOUR),
            ),
        )

        assertEquals(listOf("Soup", "Oats", "Rice"), useCase.observe().first().chips.map { it.name })
    }

    @Test
    fun theWindowWrapsAcrossMidnightAndUsesEachMealsOwnOffset() = runTest {
        val late = FakeClock(20L * 86_400_000L + 23 * HOUR + 30 * 60_000L)
        val nearMidnight = SuggestQuickMealsUseCase(favourites, meals, late)
        meals.emitMeals(
            listOf(
                meal("early", "Snack", late.epochMs - DAY + 2 * HOUR),
                meal("noon", "Lunch", late.epochMs - DAY - 11 * HOUR),
                // 17:00 UTC with offset +7h is 00:00 local the next day: inside the window of 23:30.
                meal("offset", "Tea", late.epochMs - 6 * HOUR - 30 * 60_000L, offsetSeconds = 7 * 3_600),
            ),
        )

        assertEquals(listOf("Tea", "Snack"), nearMidnight.observe().first().chips.map { it.name })
    }

    @Test
    fun mealsOlderThanThirtyDaysDoNotCount() = runTest {
        meals.emitMeals(listOf(meal("old", "Oats", now - 31 * DAY), meal("new", "Eggs", now - 29 * DAY)))

        assertEquals(listOf("Eggs"), useCase.observe().first().chips.map { it.name })
    }

    @Test
    fun favouritesComeFirstInTheirOrderAndAreNotRepeatedAsPastMeals() = runTest {
        favourites.save("f1", favourite("Oats", pinnedAt = 1))
        favourites.save("f2", favourite("Bread", pinnedAt = 2))
        meals.emitMeals(listOf(meal("a", "oats", now - DAY), meal("b", "Soup", now - DAY)))

        val chips = useCase.observe().first().chips

        assertEquals(listOf("Bread", "Oats", "Soup"), chips.map { it.name })
        assertEquals(listOf(true, true, false), chips.map { it.isFavourite })
        assertEquals(1.0, chips.first().carbsGrams)
    }

    @Test
    fun atMostSixChipsAreReturnedWithFavouritesBeforeMeals() = runTest {
        favourites.save("f1", favourite("Fav", pinnedAt = 1))
        meals.emitMeals((1..8).map { meal("m$it", "Meal $it", now - DAY - it * 1_000L) })

        val result = useCase.observe().first().chips.map { it.name }

        assertEquals(6, result.size)
        assertEquals("Fav", result.first())
        assertEquals(listOf("Meal 1", "Meal 2", "Meal 3", "Meal 4", "Meal 5"), result.drop(1))
    }

    @Test
    fun anImportedMealWithoutComponentsKeepsItsReportedCarbsAndAMealWithoutCarbsHasNone() = runTest {
        meals.emitMeals(
            listOf(imported("i", "Pasta", now - DAY, carbs = 40.0), imported("n", "Mystery", now - DAY, null)),
        )

        val byName = useCase.observe().first().chips.associateBy { it.name }

        assertEquals(40.0, byName.getValue("Pasta").carbsGrams)
        assertNull(byName.getValue("Mystery").carbsGrams)
        assertTrue(byName.getValue("Pasta").draft.components.isNotEmpty())
    }

    @Test
    fun recentRowsAreTheNewestDistinctMealsAndRepeatsCollapseKeepingTheNewest() = runTest {
        meals.emitMeals(
            listOf(
                manual("a1", "Oats", now - 3 * DAY + SIX_HOURS),
                manual("b", "Soup", now - 2 * DAY + SIX_HOURS),
                manual("a2", "  OATS ", now - DAY + SIX_HOURS),
            ),
        )

        assertEquals(listOf("a2", "b"), useCase.observe().first().recent.map { it.id })
    }

    @Test
    fun sameTextWithDifferentComponentNamesStaysDistinctInRecent() = runTest {
        meals.emitMeals(
            listOf(
                manual("a", "Lunch", now - 2 * DAY + SIX_HOURS, "Rice"),
                manual("b", "Lunch", now - DAY + SIX_HOURS, "Pasta"),
            ),
        )

        assertEquals(listOf("b", "a"), useCase.observe().first().recent.map { it.id })
    }

    @Test
    fun atMostThreeRecentRowsAndRepeatsDoNotCrowdOutOlderDistinctMeals() = runTest {
        meals.emitMeals(
            (1..30).map { manual("r$it", "Oats", now - DAY + SIX_HOURS + it * 1_000L) } +
                listOf(
                    manual("old1", "Soup", now - 4 * DAY + SIX_HOURS),
                    manual("old2", "Rice", now - 5 * DAY + SIX_HOURS),
                    manual("old3", "Eggs", now - 6 * DAY + SIX_HOURS),
                ),
        )

        assertEquals(listOf("r30", "old1", "old2"), useCase.observe().first().recent.map { it.id })
    }

    @Test
    fun recentSkipsMealsAlreadyShownAsChipsAndStillShowsThreeRows() = runTest {
        meals.emitMeals(
            listOf(
                manual("oats", "Oats", now - DAY + HOUR),
                manual("soup", "Soup", now - 2 * DAY + SIX_HOURS),
                manual("rice", "Rice", now - 3 * DAY + SIX_HOURS),
                manual("eggs", "Eggs", now - 4 * DAY + SIX_HOURS),
                manual("tea", "Tea", now - 5 * DAY + SIX_HOURS),
            ),
        )

        val suggestions = useCase.observe().first()

        assertEquals(listOf("Oats"), suggestions.chips.map { it.name })
        assertEquals(listOf("soup", "rice", "eggs"), suggestions.recent.map { it.id })
    }

    @Test
    fun recentSkipsAFavouriteByItsNameKeyAndOnlyTheChipsThatAreShown() = runTest {
        favourites.save("f1", favourite("Bread", pinnedAt = 1))
        meals.emitMeals(
            listOf(
                manual("bread", "bread ", now - DAY, "Flour"),
                manual("soup", "Soup", now - 2 * DAY + SIX_HOURS),
                manual("tea", "Tea", now - 3 * DAY + SIX_HOURS),
                manual("rice", "Rice", now - 4 * DAY + SIX_HOURS),
            ),
        )

        val suggestions = useCase.observe().first()

        assertEquals(listOf("Bread"), suggestions.chips.map { it.name })
        assertEquals(listOf("soup", "tea", "rice"), suggestions.recent.map { it.id })
    }

    @Test
    fun recentIsNotLimitedToTheChipWindowAndSkipsNothingWhenNoChipIsShown() = runTest {
        meals.emitMeals(
            listOf(
                manual("old", "Oats", now - 90 * DAY),
                imported("nameless", "", now - DAY, carbs = 5.0),
            ),
        )

        val suggestions = useCase.observe().first()

        assertEquals(emptyList(), suggestions.chips)
        assertEquals(listOf("old"), suggestions.recent.map { it.id })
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
