package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightFavouriteRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val repository = SqlDelightFavouriteRepository(database, UnconfinedTestDispatcher())

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun startsEmptyAndRoundTripsAComponentFavouriteWithAllComponentColumns() = runTest {
        assertTrue(repository.observeFavourites().first().isEmpty())
        val favourite = Favourite(
            kind = FavouriteKind.COMPONENT,
            name = "Oats",
            components = listOf(oats),
            portionFactor = 1.0,
            pinnedAtMs = 1_000,
        )

        repository.save("fav-1", favourite)

        assertEquals(favourite, repository.observeFavourites().first().single())
        val row = database.favouriteQueries.selectAll().executeAsList().single()
        assertEquals("fav-1", row.id)
        assertEquals("component", row.kind)
        assertEquals("oats", row.name_key)
        val component = database.favouriteQueries.selectComponentsByFavouriteId("fav-1").executeAsList().single()
        assertEquals(0L, component.component_order)
        assertEquals("Oats", component.name)
        assertEquals("piece", component.unit_code)
        assertEquals(2.0, component.quantity)
        assertEquals(40.0, component.grams_per_unit)
        assertEquals("soft", component.texture)
        assertEquals(0L, component.is_dish)
        assertEquals("manual", component.macro_source)
        assertEquals(30.0, component.carbs_g)
        assertEquals(5.0, component.protein_g)
        assertEquals(3.0, component.fat_g)
        assertEquals(0.75, component.sugars_share)
    }

    @Test
    fun storesAMealFavouriteWithUnscaledComponentsAndOrdersNewestPinFirst() = runTest {
        val meal = Favourite(
            kind = FavouriteKind.MEAL,
            name = "  Oats & nuts  ",
            components = listOf(oats, nuts),
            portionFactor = 1.5,
            pinnedAtMs = 2_000,
        )
        val component = Favourite(
            kind = FavouriteKind.COMPONENT,
            name = "Oats",
            components = listOf(oats),
            portionFactor = 1.0,
            pinnedAtMs = 1_000,
        )

        repository.save("fav-meal", meal)
        repository.save("fav-component", component)

        val observed = repository.observeFavourites().first()
        assertEquals(listOf(meal, component), observed)
        assertEquals(listOf(oats, nuts), observed.first().components)
        assertEquals(listOf(2.0, 1.5), observed.first().components.map { it.unitCount })
    }

    @Test
    fun repinningTheSameKindAndNameReplacesPayloadAndComponentsWithoutADuplicateRow() = runTest {
        val original = Favourite(
            kind = FavouriteKind.MEAL,
            name = "Breakfast",
            components = listOf(oats, nuts),
            portionFactor = 1.0,
            pinnedAtMs = 1_000,
        )
        repository.save("fav-1", original)

        val replacement = Favourite(
            kind = FavouriteKind.MEAL,
            name = "Breakfast",
            components = listOf(oats.copy(unitCount = 3.0)),
            portionFactor = 2.0,
            pinnedAtMs = 4_000,
        )
        repository.save("fav-2", replacement)

        assertEquals(listOf(replacement), repository.observeFavourites().first())
        val rows = database.favouriteQueries.selectAll().executeAsList()
        assertEquals(1, rows.size)
        assertEquals("fav-1", rows.single().id)
        val components = database.favouriteQueries.selectComponentsByFavouriteId("fav-1").executeAsList()
        assertEquals(listOf("Oats"), components.map { it.name })
        assertEquals(listOf(3.0), components.map { it.quantity })
    }

    @Test
    fun cyrillicNamesDifferingOnlyInCaseAndWhitespaceAreTheSameFavourite() = runTest {
        repository.save(
            "fav-1",
            Favourite(
                kind = FavouriteKind.COMPONENT,
                name = "Яблоко",
                components = listOf(oats),
                pinnedAtMs = 1_000,
            ),
        )
        val replacement = Favourite(
            kind = FavouriteKind.COMPONENT,
            name = "  ЯБЛОКО  ",
            components = listOf(oats.copy(unitCount = 3.0)),
            pinnedAtMs = 2_000,
        )

        repository.save("fav-2", replacement)

        val rows = database.favouriteQueries.selectAll().executeAsList()
        assertEquals(1, rows.size)
        assertEquals("яблоко", rows.single().name_key)
        assertEquals(listOf(replacement), repository.observeFavourites().first())
    }

    @Test
    fun theSameNameUnderDifferentKindsStaysSeparate() = runTest {
        val component = Favourite(
            kind = FavouriteKind.COMPONENT,
            name = "Tea",
            components = listOf(oats),
            pinnedAtMs = 1_000,
        )
        val meal = Favourite(
            kind = FavouriteKind.MEAL,
            name = "Tea",
            components = listOf(oats),
            pinnedAtMs = 2_000,
        )

        repository.save("fav-component", component)
        repository.save("fav-meal", meal)

        assertEquals(listOf(meal, component), repository.observeFavourites().first())
        assertEquals(2, database.favouriteQueries.selectAll().executeAsList().size)
    }

    @Test
    fun unpinDeletesTheFavouriteAndItsComponentsAndLeavesOthers() = runTest {
        val meal = Favourite(
            kind = FavouriteKind.MEAL,
            name = "Oats bowl",
            components = listOf(oats, nuts),
            pinnedAtMs = 2_000,
        )
        val component = Favourite(
            kind = FavouriteKind.COMPONENT,
            name = "Oats",
            components = listOf(oats),
            pinnedAtMs = 1_000,
        )
        repository.save("fav-meal", meal)
        repository.save("fav-component", component)

        repository.unpin(FavouriteKind.MEAL, "  OATS BOWL  ")

        assertEquals(listOf(component), repository.observeFavourites().first())
        assertNull(database.favouriteQueries.selectByKindAndNameKey("meal", "oats bowl").executeAsOneOrNull())
        assertTrue(database.favouriteQueries.selectComponentsByFavouriteId("fav-meal").executeAsList().isEmpty())
        assertEquals(listOf(oats), repository.observeFavourites().first().single().components)
    }

    @Test
    fun unpinUnknownFavouriteIsANoOp() = runTest {
        repository.save(
            "fav-1",
            Favourite(
                kind = FavouriteKind.COMPONENT,
                name = "Oats",
                components = listOf(oats),
                pinnedAtMs = 1_000,
            ),
        )

        repository.unpin(FavouriteKind.MEAL, "Missing")

        assertEquals(1, database.favouriteQueries.selectAll().executeAsList().size)
    }

    private companion object {
        val oats = MealComponent(
            name = "Oats",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 30.0, proteinGrams = 5.0, fatGrams = 3.0),
            gramsPerUnit = 40.0,
            texture = MealTexture.SOFT,
            isDish = false,
            macroSource = MacroSource.MANUAL,
            sugarsShare = 0.75,
        )
        val nuts = MealComponent(
            name = "Nuts",
            naturalUnit = NaturalUnit.fromCode("handful"),
            unitCount = 1.5,
            macrosPerUnit = Macronutrients(carbsGrams = 5.0, proteinGrams = 4.0, fatGrams = 12.0),
            gramsPerUnit = 30.0,
            texture = MealTexture.SOLID,
            isDish = true,
            macroSource = MacroSource.LIBRARY,
        )
    }
}
