package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightMealRepositoryNewFieldsTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val repository = SqlDelightMealRepository(database, UnconfinedTestDispatcher())

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun roundTripsEveryNewMealAndComponentField() = runTest {
        val soup = MealComponent(
            name = "Beet soup",
            naturalUnit = NaturalUnit("handful"),
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 10.0, proteinGrams = 5.0, fatGrams = 2.0),
            gramsPerUnit = 30.0,
            texture = MealTexture.SOFT,
            isDish = true,
            macroSource = MacroSource.HISTORY,
            sugarsShare = 0.75,
        )
        val reading = MealReading(
            id = "id-1",
            meal = MealRecord(
                text = "beet soup",
                components = listOf(soup),
                reportedCarbsGrams = 41.0,
                source = SourceId.LOCAL_COMPANION,
                portionFactor = 1.5,
                duration = MealDuration.ABOUT_30,
            ),
            eventTime = EventTime(utcEpochMs = BASE_MS, utcOffsetSeconds = 7_200),
            externalId = "ext-1",
            updatedAtMs = NOW_MS,
            sourceRevision = 1,
        )

        repository.importBatch(listOf(MealImportWrite.Active(reading)))

        val stored = repository.observeMealsBetween(0, Long.MAX_VALUE).first().single()
        assertEquals(reading, stored)
        assertEquals(1.5, stored.meal.portionFactor)
        assertEquals(MealDuration.ABOUT_30, stored.meal.duration)
        assertEquals(listOf(soup), stored.meal.components)
        val mealRow = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals(1.5, mealRow.portion_factor)
        assertEquals(30L, mealRow.duration_minutes)
        val componentRow = database.mealQueries.selectComponentsByMealId("id-1").executeAsList().single()
        assertEquals("handful", componentRow.unit_code)
        assertEquals(30.0, componentRow.grams_per_unit)
        assertEquals("soft", componentRow.texture)
        assertEquals(1L, componentRow.is_dish)
        assertEquals("history", componentRow.macro_source)
        assertEquals(0.75, componentRow.sugars_share)
    }

    @Test
    fun unknownStoredUnitReadsAsUserUnitAndUnknownMetadataReadsAsNull() = runTest {
        database.mealQueries.insert(
            id = "id-1",
            timestamp_utc_ms = BASE_MS,
            utc_offset_sec = 0,
            source = SourceId.LOCAL_COMPANION.value,
            external_id = "ext-1",
            source_revision = 1,
            updated_at_ms = NOW_MS,
            deleted_at_ms = null,
            deleted_by = null,
            text = "beet soup",
            portion_factor = 1.0,
            duration_minutes = 12,
            photo_file_ref = null,
            reported_carbs_g = null,
            reported_protein_g = null,
            reported_fat_g = null,
            carbs_source = null,
            analysis_text = null,
            search_key = null,
        )
        database.mealQueries.insertComponent(
            meal_id = "id-1",
            component_order = 0,
            name = "Beet soup",
            unit_code = "handful",
            quantity = 1.0,
            grams_per_unit = null,
            texture = "crispy",
            is_dish = 0,
            macro_source = "other",
            carbs_g = 10.0,
            protein_g = 2.0,
            fat_g = 1.0,
            name_key = null,
            sugars_share = null,
        )

        val stored = repository.observeMealsBetween(0, Long.MAX_VALUE).first().single()

        assertNull(stored.meal.duration)
        val component = stored.meal.components.single()
        assertEquals(NaturalUnit("handful"), component.naturalUnit)
        assertEquals("handful", component.naturalUnit.code)
        assertFalse(component.naturalUnit.isBuiltIn)
        assertNull(component.texture)
        assertNull(component.macroSource)
        assertFalse(component.isDish)
    }

    private companion object {
        const val BASE_MS = 1_700_000_000_000L
        const val NOW_MS = 1_700_000_001_000L
    }
}
