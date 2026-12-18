package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MealPhotoMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionSixteenCopiesTheSinglePhotoAsOrdinalZero() {
        LevelADatabase.Schema.create(driver).value
        driver.execute(null, "DROP TABLE meal_photo", 0)
        insertMeal("with-photo", "a.jpg")
        insertMeal("without-photo", null)

        LevelADatabase.Schema.migrate(driver, oldVersion = 16, newVersion = 17).value

        assertEquals(listOf(Triple("with-photo", 0L, "a.jpg")), photoRows())
        val freshDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            LevelADatabase.Schema.create(freshDriver).value
            assertEquals(columnsOf(freshDriver), columnsOf(driver))
        } finally {
            freshDriver.close()
        }
    }

    @Test
    fun freshDatabaseHasTheMealPhotoTable() {
        LevelADatabase.Schema.create(driver).value

        assertEquals(setOf("meal_id", "ordinal", "photo_ref"), columnsOf(driver))
        assertEquals(emptyList(), photoRows())
    }

    private fun insertMeal(id: String, photo: String?) {
        val ref = photo?.let { "'$it'" } ?: "NULL"
        driver.execute(
            null,
            "INSERT INTO meal(id, timestamp_utc_ms, utc_offset_sec, source, updated_at_ms, text, photo_file_ref) " +
                "VALUES ('$id', 1, 0, 'manual', 1, 't', $ref)",
            0,
        ).value
    }

    private fun photoRows(): List<Triple<String, Long, String>> {
        val rows = mutableListOf<Triple<String, Long, String>>()
        driver.executeQuery(
            identifier = null,
            sql = "SELECT meal_id, ordinal, photo_ref FROM meal_photo ORDER BY meal_id, ordinal",
            mapper = { cursor ->
                while (cursor.next().value) {
                    rows += Triple(cursor.getString(0)!!, cursor.getLong(1)!!, cursor.getString(2)!!)
                }
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return rows
    }

    private fun columnsOf(target: JdbcSqliteDriver): Set<String> {
        val columns = mutableSetOf<String>()
        target.executeQuery(
            identifier = null,
            sql = "PRAGMA table_info(meal_photo)",
            mapper = { cursor ->
                while (cursor.next().value) cursor.getString(1)?.let(columns::add)
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return columns
    }
}
