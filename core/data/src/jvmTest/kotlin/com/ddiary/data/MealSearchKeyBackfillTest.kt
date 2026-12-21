package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class MealSearchKeyBackfillTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun fillsNullKeysInBatchesWithKotlinLowercaseAndASecondRunIsANoOp() = runTest {
        seedRows()
        val backfill = MealSearchKeyBackfill(database, UnconfinedTestDispatcher(testScheduler))

        assertEquals((501 + 1) + (2 + 1), backfill.run())

        assertFilledKeys()
        assertSecondRunIsANoOp(backfill)
    }

    @Test
    fun runsOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val backfill = MealSearchKeyBackfill(database, dispatcher)

        assertEquals(0, backfill.run())
        assertTrue(dispatcher.dispatchCount > 0, "backfill must run on the injected I/O dispatcher")
    }

    private fun seedRows() {
        database.transaction {
            repeat(501) { index ->
                insertRawMeal(
                    id = "bulk-$index",
                    text = "Bulk Meal $index",
                    timestamp = 1_000 + index.toLong(),
                    externalId = "bulk-ext-$index",
                    searchKey = null,
                )
            }
            insertRawMeal(
                id = "cyrillic",
                text = "  БОРЩ Домашний",
                timestamp = 9_000,
                externalId = "ext-cyrillic",
                searchKey = null,
            )
            insertRawComponent("cyrillic", 0, "Свёкла", nameKey = null)
            insertRawComponent("cyrillic", 1, "Лук", nameKey = null)
            insertRawMeal(
                id = "already",
                text = "Already",
                timestamp = 10_000,
                externalId = "ext-already",
                searchKey = "already key",
            )
            insertRawComponent("already", 0, "Already", nameKey = "already key")
            insertRawMeal(
                id = "trimmed",
                text = "Trimmed",
                timestamp = 11_000,
                externalId = "ext-trimmed",
                searchKey = "trimmed key",
            )
            insertRawComponent("trimmed", 0, "  Свёкла  ", nameKey = null)
        }
    }

    private fun assertFilledKeys() {
        val rows = database.mealQueries.selectAllForAudit().executeAsList().associateBy { it.id }
        assertEquals("bulk meal 0", rows.getValue("bulk-0").search_key)
        assertEquals("борщ домашний свёкла лук", rows.getValue("cyrillic").search_key)
        assertEquals("already key", rows.getValue("already").search_key)
        assertEquals("trimmed key", rows.getValue("trimmed").search_key)
        assertEquals(
            listOf("свёкла", "лук"),
            database.mealQueries.selectComponentsByMealId("cyrillic").executeAsList().map { it.name_key },
        )
        assertEquals(
            "свёкла",
            database.mealQueries.selectComponentsByMealId("trimmed").executeAsList().single().name_key,
        )
        assertTrue(database.mealQueries.selectMealsMissingSearchKey(1_000).executeAsList().isEmpty())
        assertTrue(database.mealQueries.selectComponentsMissingNameKey(1_000).executeAsList().isEmpty())
        assertEquals(
            listOf("cyrillic"),
            database.mealQueries.observeMealsMatching("борщ").executeAsList().map { it.id },
        )
    }

    private suspend fun assertSecondRunIsANoOp(backfill: MealSearchKeyBackfill) {
        val rows = database.mealQueries.selectAllForAudit().executeAsList()
        val ids = rows.map { it.id }
        val mealSnapshot = rows.associate { it.id to it.search_key }
        val componentSnapshot = database.mealQueries.selectComponentsByMealIds(ids)
            .executeAsList()
            .associate { "${it.meal_id}:${it.component_order}" to it.name_key }

        assertEquals(0, backfill.run())

        assertEquals(
            mealSnapshot,
            database.mealQueries.selectAllForAudit().executeAsList().associate { it.id to it.search_key },
        )
        assertEquals(
            componentSnapshot,
            database.mealQueries.selectComponentsByMealIds(ids)
                .executeAsList()
                .associate { "${it.meal_id}:${it.component_order}" to it.name_key },
        )
    }

    private fun insertRawMeal(
        id: String,
        text: String,
        timestamp: Long,
        externalId: String?,
        searchKey: String?,
    ) {
        database.mealQueries.insert(
            id = id,
            timestamp_utc_ms = timestamp,
            utc_offset_sec = 0,
            source = "local_companion",
            external_id = externalId,
            source_revision = 1,
            updated_at_ms = timestamp,
            deleted_at_ms = null,
            deleted_by = null,
            text = text,
            portion_factor = 1.0,
            duration_minutes = null,
            photo_file_ref = null,
            reported_carbs_g = null,
            reported_protein_g = null,
            reported_fat_g = null,
            carbs_source = null,
            analysis_text = null,
            search_key = searchKey,
        )
    }

    private fun insertRawComponent(
        mealId: String,
        order: Long,
        name: String,
        nameKey: String?,
    ) {
        database.mealQueries.insertComponent(
            meal_id = mealId,
            component_order = order,
            name = name,
            unit_code = "piece",
            quantity = 1.0,
            grams_per_unit = 50.0,
            texture = null,
            is_dish = 0,
            macro_source = null,
            carbs_g = 10.0,
            protein_g = 2.0,
            fat_g = 1.0,
            name_key = nameKey,
            sugars_share = null,
        )
    }

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }
}
