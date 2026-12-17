package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.domain.meal.NaturalUnit
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SqlDelightFoodDefaultsSourceTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val source = SqlDelightFoodDefaultsSource(LevelADatabase(driver))

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun lookupFindsTheRussianNameInLowerAndTitleCase() {
        val lower = source.lookup("яйцо")

        assertEquals(listOf("Egg, whole, raw, fresh (large)"), lower.map { it.name })
        assertEquals("Яйцо", lower.single().nameRu)
        assertEquals(lower, source.lookup("Яйцо"))
        assertEquals(lower, source.lookup("  Яйцо  "))
        assertEquals("Banana, raw (medium)", source.lookup("Банан").single().name)
        assertEquals("Banana, raw (medium)", source.lookup("банан").single().name)
    }

    @Test
    fun lookupFindsFoodsByEnglishNameAndEnglishAndRussianAliases() {
        assertEquals("Banana, raw (medium)", source.lookup("banana").single().name)
        assertEquals("Банан", source.lookup("banana").single().nameRu)
        assertEquals("Bread, rye (regular slice)", source.lookup("ржаной хлеб").single().name)
        assertEquals("Bread, rye (regular slice)", source.lookup("хлеб").single().name)
        assertEquals("Apple, raw, with skin (medium)", source.lookup("яблоки").single().name)
        assertEquals("Chicken breast, boneless, skinless, cooked, roasted", source.lookup("грудка").single().name)
        assertEquals("Rice, white, long-grain, regular, cooked", source.lookup("рис").single().name)
        assertEquals("Egg, whole, raw, fresh (large)", source.lookup("яйца").single().name)
    }

    @Test
    fun lookupReturnsEmptyWhenNothingMatchesOrTheQueryIsBlank() {
        assertTrue(source.lookup("pizza").isEmpty())
        assertTrue(source.lookup("pineapple").isEmpty())
        assertTrue(source.lookup("eggplant").isEmpty())
        assertTrue(source.lookup("").isEmpty())
        assertTrue(source.lookup("   ").isEmpty())
    }

    @Test
    fun lookupMapsSourcedValuesAndNullOptionals() {
        val egg = source.lookup("egg, whole").single()

        assertEquals(NaturalUnit.PIECE, egg.naturalUnit)
        assertEquals(50.0, egg.unitGrams)
        assertEquals(0.36, egg.carbsPerUnitGrams)
        assertEquals(6.3, egg.proteinPerUnitGrams)
        assertEquals(4.8, egg.fatPerUnitGrams)
        assertEquals("USDA FoodData Central SR Legacy, FDC ID 171287", egg.source)
        assertNull(egg.texture)
        assertNull(egg.smallGrams)
        assertNull(egg.largeGrams)
    }

    @Test
    fun portionConversionReturnsCountedUnitGramsAndSource() {
        val conversion = source.findPortionConversion("banana", NaturalUnit.PIECE)

        assertEquals("Banana, raw (medium)", conversion?.food)
        assertEquals(NaturalUnit.PIECE, conversion?.unit)
        assertEquals(118.0, conversion?.gramsPerUnit)
        assertEquals("USDA FoodData Central SR Legacy, FDC ID 173944", conversion?.source)
        assertEquals(1.0, source.findPortionConversion("Куриная грудка", NaturalUnit.G)?.gramsPerUnit)
    }

    @Test
    fun portionConversionReturnsNullForUnknownFoodOrUnit() {
        assertNull(source.findPortionConversion("banana", NaturalUnit.SLICE))
        assertNull(source.findPortionConversion("pizza", NaturalUnit.PIECE))
        assertNull(source.findPortionConversion("pineapple", NaturalUnit.PIECE))
        assertNull(source.findPortionConversion("eggplant", NaturalUnit.PIECE))
        assertNull(source.findPortionConversion("ban", NaturalUnit.PIECE))
        assertNull(source.findPortionConversion("", NaturalUnit.PIECE))
        assertNull(source.findPortionConversion("   ", NaturalUnit.PIECE))
    }
}
