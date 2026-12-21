package com.ddiary.data.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FoodDefaultMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionElevenCreatesAndSeedsTheFoodDefaults() {
        LevelADatabase.Schema.migrate(driver, oldVersion = 11, newVersion = 12).value
        // 19.sqm adds sugars_share; this partial migration stops before it,
        // so apply it by hand to read the rows with the fresh-schema columns.
        driver.execute(null, "ALTER TABLE food_default ADD COLUMN sugars_share REAL", 0)
        val migrated = LevelADatabase(driver).foodDefaultQueries.selectAll().executeAsList()

        // Migration 20 (T08.30) changes texture, sugars_share and the rice source, so compare only the
        // columns that this seed defines; SeededFoodSugarsAndTextureTest checks the later values.
        val freshDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val fresh = try {
            LevelADatabase.Schema.create(freshDriver).value
            LevelADatabase(freshDriver).foodDefaultQueries.selectAll().executeAsList()
        } finally {
            freshDriver.close()
        }
        assertEquals(fresh.map(::withoutLaterColumns), migrated.map(::withoutLaterColumns))

        assertSeededRows(LevelADatabase(driver))
    }

    @Test
    fun freshDatabaseCreatesAndSeedsTheSameFoodDefaults() {
        LevelADatabase.Schema.create(driver).value

        assertSeededRows(LevelADatabase(driver))
    }

    @Test
    fun everySeededRowMatchesTheCliFoodDefaultsJson() {
        LevelADatabase.Schema.create(driver).value
        val rows = LevelADatabase(driver).foodDefaultQueries.selectAll().executeAsList()
        val entriesByName = cliFoodDefaults().associateBy { it.name }

        assertEquals(entriesByName.keys, rows.map { it.name_en }.toSet())
        for (row in rows) {
            assertTrue(row.source.isNotBlank(), "Every seeded row must cite a source: ${row.id}")
            assertTrue(row.name_ru.isNotBlank(), "Every seeded row must have a Russian name: ${row.id}")
            val entry = entriesByName.getValue(row.name_en)
            assertEquals(entry.naturalUnit, row.unit_code)
            assertEquals(entry.unitGrams, row.grams_per_unit)
            assertEquals(entry.carbsPerUnitG, row.carbs_g)
            assertEquals(entry.proteinPerUnitG, row.protein_g)
            assertEquals(entry.fatPerUnitG, row.fat_g)
            assertEquals(entry.source, row.source)
            assertNull(row.small_grams)
            assertNull(row.large_grams)
            val storedAliases = row.aliases.split('\n')
            assertTrue(
                storedAliases.containsAll(entry.aliases),
                "Row ${row.id} must keep every CLI alias, stored: ${row.aliases}",
            )
        }
    }

    private fun withoutLaterColumns(row: Food_default): Food_default =
        row.copy(texture = null, sugars_share = null, source = "")

    private fun assertSeededRows(database: LevelADatabase) {
        val rows = database.foodDefaultQueries.selectAll().executeAsList()
        assertEquals(6, rows.size)
        assertEquals(
            setOf(
                "Egg, whole, raw, fresh (large)",
                "Bread, rye (regular slice)",
                "Banana, raw (medium)",
                "Apple, raw, with skin (medium)",
                "Chicken breast, boneless, skinless, cooked, roasted",
                "Rice, white, long-grain, regular, cooked",
            ),
            rows.map { it.name_en }.toSet(),
        )
        assertEquals(6, rows.map { it.id }.toSet().size)
        assertTrue(rows.all { it.unit_code in setOf("piece", "slice", "g") })
        assertTrue(rows.all { it.source.isNotBlank() })
    }

    private fun cliFoodDefaults(): List<CliEntry> {
        val relative = "tools/meal-ai-cli/src/main/resources/food-defaults.json"
        val roots = generateSequence(File("").absoluteFile) { it.parentFile }.toList()
        val file = roots.firstNotNullOfOrNull { root ->
            File(root, relative).takeIf(File::isFile)
        } ?: error("Cannot locate $relative from ${File("").absolutePath}")
        val raw = file.readText(Charsets.UTF_8)
        val entriesBlock = Regex("\"entries\"\\s*:\\s*\\[(.*)]\\s*}", RegexOption.DOT_MATCHES_ALL)
            .find(raw)?.groupValues?.get(1) ?: error("Missing entries array in $relative")
        return Regex("\\{[^{}]*}").findAll(entriesBlock).map { match ->
            val obj = match.value
            CliEntry(
                name = stringField(obj, "name"),
                aliases = stringListField(obj, "aliases"),
                naturalUnit = stringField(obj, "natural_unit"),
                unitGrams = numberField(obj, "unit_grams"),
                carbsPerUnitG = numberField(obj, "carbs_per_unit_g"),
                proteinPerUnitG = numberField(obj, "protein_per_unit_g"),
                fatPerUnitG = numberField(obj, "fat_per_unit_g"),
                source = stringField(obj, "source"),
            )
        }.toList()
    }

    private fun stringField(obj: String, key: String): String =
        Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(obj)?.groupValues?.get(1)
            ?: error("Missing string field '$key' in $obj")

    private fun stringListField(obj: String, key: String): List<String> {
        val block = Regex("\"$key\"\\s*:\\s*\\[([^]]*)]").find(obj)?.groupValues?.get(1)
            ?: error("Missing list field '$key' in $obj")
        return Regex("\"([^\"]*)\"").findAll(block).map { it.groupValues[1] }.toList()
    }

    private fun numberField(obj: String, key: String): Double =
        Regex("\"$key\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?)")
            .find(obj)?.groupValues?.get(1)?.toDouble()
            ?: error("Missing number field '$key' in $obj")

    private data class CliEntry(
        val name: String,
        val aliases: List<String>,
        val naturalUnit: String,
        val unitGrams: Double,
        val carbsPerUnitG: Double,
        val proteinPerUnitG: Double,
        val fatPerUnitG: Double,
        val source: String,
    )
}
