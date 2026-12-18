package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.CarbsSource
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightMealManualRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val repository = SqlDelightMealRepository(database, UnconfinedTestDispatcher())

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun insertManualStoresMealAndComponentsAtomicallyWithUnscaledComponents() = runTest {
        val reading = manualReading(id = "meal-1")

        repository.insertManual(reading)

        assertEquals(reading, repository.findActiveById("meal-1"))
        assertEquals(reading, repository.observeMealsBetween(0, Long.MAX_VALUE).first().single())
        assertEquals(reading, repository.observeLatestMeals(3).first().single())
        assertTrue(repository.observeHasMealsBefore(BASE_MS + 1).first())
        val row = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals("manual", row.source)
        assertNull(row.external_id)
        assertNull(row.source_revision)
        assertEquals(1.5, row.portion_factor)
        assertEquals(30L, row.duration_minutes)
        assertNull(row.deleted_at_ms)
        assertNull(row.deleted_by)
        assertEquals("  Oats & nuts  ", row.text)
        assertNull(row.photo_file_ref)
        assertNull(row.reported_carbs_g)
        assertNull(row.reported_protein_g)
        assertNull(row.reported_fat_g)
        assertNull(row.carbs_source)
        assertNull(row.analysis_text)
        val components = database.mealQueries.selectComponentsByMealId("meal-1").executeAsList()
        assertEquals(listOf("Oats", "Nuts"), components.map { it.name })
        assertEquals(listOf(0L, 1L), components.map { it.component_order })
        assertEquals(listOf(2.0, 1.5), components.map { it.quantity })
        assertEquals(listOf("piece", "handful"), components.map { it.unit_code })
        assertEquals(listOf(40.0, 30.0), components.map { it.grams_per_unit })
        assertEquals(listOf("soft", "solid"), components.map { it.texture })
        assertEquals(listOf(0L, 1L), components.map { it.is_dish })
        assertEquals(listOf("manual", "library"), components.map { it.macro_source })
        assertEquals(listOf(30.0, 5.0), components.map { it.carbs_g })
        assertEquals(listOf(5.0, 4.0), components.map { it.protein_g })
        assertEquals(listOf(3.0, 12.0), components.map { it.fat_g })
        assertEquals(2.0, reading.meal.components.first().unitCount)
        assertEquals(825.0, requireNotNull(reading.meal.kcal), 1e-9)
    }

    @Test
    fun findActiveByIdReturnsNullForSoftDeletedOrMissingRows() = runTest {
        assertNull(repository.findActiveById("missing"))
        repository.insertManual(manualReading(id = "meal-1"))

        assertTrue(repository.softDelete("meal-1", NOW_MS + 5_000))
        assertNull(repository.findActiveById("meal-1"))
    }

    @Test
    fun updateReplacesEditableFieldsAndComponentsAndKeepsProvenance() = runTest {
        val original = manualReading(id = "meal-1").copy(
            meal = MealRecord(
                text = "Original",
                components = listOf(oats),
                reportedCarbsGrams = 41.0,
                reportedProteinGrams = 2.0,
                reportedFatGrams = 1.0,
                carbsSource = CarbsSource.ANCHOR,
                analysis = "opaque",
                source = SourceId.MANUAL,
                portionFactor = 1.0,
                duration = MealDuration.AT_ONCE,
            ),
            externalId = "ext-orig",
            sourceRevision = 3,
            photoRefs = listOf("photo-orig", "photo-b"),
        )
        repository.insertManual(original)
        val replacement = toast
        val edited = original.copy(
            meal = MealRecord(
                text = "Toast",
                components = listOf(replacement),
                source = SourceId.MANUAL,
                portionFactor = 2.0,
                duration = MealDuration.OVER_45,
            ),
            eventTime = EventTime(utcEpochMs = BASE_MS - 60_000, utcOffsetSeconds = 3_600),
            externalId = "ext-new",
            updatedAtMs = NOW_MS + 10_000,
            sourceRevision = 9,
            photoRefs = listOf("photo-new"),
        )

        assertTrue(repository.update(edited))

        val stored = requireNotNull(repository.findActiveById("meal-1"))
        assertEquals("meal-1", stored.id)
        assertEquals("Toast", stored.meal.text)
        assertEquals(listOf(replacement), stored.meal.components)
        assertEquals(2.0, stored.meal.portionFactor)
        assertEquals(MealDuration.OVER_45, stored.meal.duration)
        assertEquals(edited.eventTime, stored.eventTime)
        assertEquals(NOW_MS + 10_000, stored.updatedAtMs)
        assertEquals(SourceId.MANUAL, stored.source)
        assertEquals("ext-orig", stored.externalId)
        assertEquals(3, stored.sourceRevision)
        assertEquals(listOf("photo-new"), stored.photoRefs)
        assertEquals(41.0, stored.meal.reportedCarbsGrams)
        assertEquals(2.0, stored.meal.reportedProteinGrams)
        assertEquals(1.0, stored.meal.reportedFatGrams)
        assertEquals(CarbsSource.ANCHOR, stored.meal.carbsSource)
        assertEquals("opaque", stored.meal.analysis)
        val componentRows = database.mealQueries.selectComponentsByMealId("meal-1").executeAsList()
        assertEquals(listOf("Toast"), componentRows.map { it.name })
        assertEquals(listOf(2.0), componentRows.map { it.quantity })
    }

    @Test
    fun updateDoesNothingWhileRowIsSoftDeletedAndOnMissingRow() = runTest {
        val original = manualReading(id = "meal-1")
        repository.insertManual(original)
        repository.softDelete("meal-1", NOW_MS + 5_000)
        val edited = original.copy(
            meal = original.meal.copy(text = "Should not apply", components = listOf(toast), portionFactor = 2.0),
            updatedAtMs = NOW_MS + 10_000,
        )

        assertFalse(repository.update(edited))

        assertNull(repository.findActiveById("meal-1"))
        val row = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals(original.meal.text, row.text)
        assertEquals(1.5, row.portion_factor)
        assertEquals("user", row.deleted_by)
        assertEquals(NOW_MS + 5_000, row.deleted_at_ms)
        assertEquals(
            listOf("Oats", "Nuts"),
            database.mealQueries.selectComponentsByMealId("meal-1").executeAsList().map { it.name },
        )

        assertFalse(
            repository.update(
                manualReading(id = "missing").copy(
                    meal = MealRecord(text = "Toast", components = listOf(toast), source = SourceId.MANUAL),
                ),
            ),
        )
        assertTrue(database.mealQueries.selectComponentsByMealId("missing").executeAsList().isEmpty())
    }

    @Test
    fun updateReturnsFalseWhenMealIsSoftDeletedBetweenFindAndUpdate() = runTest {
        val original = manualReading(id = "meal-1")
        repository.insertManual(original)
        val found = requireNotNull(repository.findActiveById("meal-1"))
        repository.softDelete("meal-1", NOW_MS + 5_000)

        assertFalse(
            repository.update(
                found.copy(
                    meal = found.meal.copy(text = "Should not apply", components = listOf(toast)),
                    updatedAtMs = NOW_MS + 10_000,
                ),
            ),
        )

        assertNull(repository.findActiveById("meal-1"))
        val row = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals(original.meal.text, row.text)
        assertEquals(NOW_MS, row.updated_at_ms)
        assertEquals(
            listOf("Oats", "Nuts"),
            database.mealQueries.selectComponentsByMealId("meal-1").executeAsList().map { it.name },
        )
    }

    @Test
    fun insertManualRollsBackMealWhenComponentInsertFails() = runTest {
        failMealComponentInserts()

        assertFails {
            repository.insertManual(manualReading(id = "meal-1"))
        }

        assertTrue(database.mealQueries.selectAllForAudit().executeAsList().isEmpty())
        assertNull(repository.findActiveById("meal-1"))
        assertTrue(database.mealQueries.selectComponentsByMealId("meal-1").executeAsList().isEmpty())
    }

    @Test
    fun updateRollsBackMealAndComponentsWhenComponentInsertFails() = runTest {
        val original = manualReading(id = "meal-1")
        repository.insertManual(original)
        failMealComponentInserts()
        val edited = original.copy(
            meal = original.meal.copy(text = "Toast", components = listOf(toast), portionFactor = 2.0),
            eventTime = EventTime(utcEpochMs = BASE_MS - 60_000, utcOffsetSeconds = 3_600),
            updatedAtMs = NOW_MS + 10_000,
        )

        assertFails {
            repository.update(edited)
        }

        val row = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals(original.meal.text, row.text)
        assertEquals(original.meal.portionFactor, row.portion_factor)
        assertEquals(BASE_MS, row.timestamp_utc_ms)
        assertEquals(7_200L, row.utc_offset_sec)
        assertEquals(30L, row.duration_minutes)
        assertEquals(NOW_MS, row.updated_at_ms)
        val components = database.mealQueries.selectComponentsByMealId("meal-1").executeAsList()
        assertEquals(listOf("Oats", "Nuts"), components.map { it.name })
        assertEquals(listOf(2.0, 1.5), components.map { it.quantity })
        assertEquals(original, repository.findActiveById("meal-1"))
    }

    @Test
    fun softDeleteAndRestoreManualMealUseUserMarker() = runTest {
        repository.insertManual(manualReading(id = "meal-1"))

        assertTrue(repository.softDelete("meal-1", NOW_MS + 5_000))
        assertFalse(repository.softDelete("meal-1", NOW_MS + 6_000))
        val deleted = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals(NOW_MS + 5_000, deleted.deleted_at_ms)
        assertEquals("user", deleted.deleted_by)
        assertEquals("  Oats & nuts  ", deleted.text)
        assertEquals(NOW_MS, deleted.updated_at_ms)
        assertTrue(repository.observeMealsBetween(0, Long.MAX_VALUE).first().isEmpty())
        assertTrue(repository.observeLatestMeals(3).first().isEmpty())
        assertFalse(repository.observeHasMealsBefore(BASE_MS + 1).first())

        assertTrue(repository.restore("meal-1"))
        assertFalse(repository.restore("meal-1"))
        assertFalse(repository.restore("missing"))
        val restored = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertNull(restored.deleted_at_ms)
        assertNull(restored.deleted_by)
        assertEquals(manualReading(id = "meal-1"), repository.findActiveById("meal-1"))
        assertEquals(manualReading(id = "meal-1"), repository.observeMealsBetween(0, Long.MAX_VALUE).first().single())
    }

    @Test
    fun softDeleteAndRestoreImportedMealAndUserDeletionSurvivesLaterImports() = runTest {
        val imported = importedReading(id = "meal-imported-1", externalId = "ext-1", revision = 1, text = "beet soup")
        repository.importBatch(listOf(MealImportWrite.Active(imported)))

        assertTrue(repository.softDelete("meal-imported-1", NOW_MS + 5_000))
        val deleted = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals("user", deleted.deleted_by)
        assertEquals(NOW_MS + 5_000, deleted.deleted_at_ms)

        val activeResult = repository.importBatch(
            listOf(
                MealImportWrite.Active(
                    importedReading("other-id", "ext-1", 5, "changed"),
                ),
            ),
        )
        assertEquals(MealImportWriteResult(written = 0, ignored = 1), activeResult)
        val sourceDeleteResult = repository.importBatch(
            listOf(
                MealImportWrite.Deleted(
                    source = SourceId.LOCAL_COMPANION,
                    externalId = "ext-1",
                    sourceRevision = 6,
                    updatedAtMs = NOW_MS + 7_000,
                    deletedAtMs = NOW_MS + 7_000,
                ),
            ),
        )
        assertEquals(MealImportWriteResult(written = 0, ignored = 1), sourceDeleteResult)
        val stillDeleted = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals("beet soup", stillDeleted.text)
        assertEquals("user", stillDeleted.deleted_by)
        assertEquals(NOW_MS + 5_000, stillDeleted.deleted_at_ms)

        assertTrue(repository.restore("meal-imported-1"))
        val restored = requireNotNull(repository.findActiveById("meal-imported-1"))
        assertEquals("beet soup", restored.meal.text)
        assertEquals("ext-1", restored.externalId)
        assertEquals(1, restored.sourceRevision)

        val afterRestore = repository.importBatch(
            listOf(MealImportWrite.Active(importedReading("other-id", "ext-1", 7, "fresh import"))),
        )
        assertEquals(MealImportWriteResult(written = 1, ignored = 0), afterRestore)
        assertEquals("fresh import", requireNotNull(repository.findActiveById("meal-imported-1")).meal.text)
    }

    @Test
    fun writeAndReadMethodsRunOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val dispatchedRepository = SqlDelightMealRepository(database, dispatcher)
        val reading = manualReading(id = "meal-1")

        dispatchedRepository.insertManual(reading)
        val afterInsert = dispatcher.dispatchCount
        dispatchedRepository.findActiveById("meal-1")
        val afterFind = dispatcher.dispatchCount
        dispatchedRepository.update(reading.copy(updatedAtMs = NOW_MS + 1_000))
        val afterUpdate = dispatcher.dispatchCount
        dispatchedRepository.softDelete("meal-1", NOW_MS + 2_000)
        val afterDelete = dispatcher.dispatchCount
        dispatchedRepository.restore("meal-1")
        val afterRestore = dispatcher.dispatchCount

        assertTrue(afterInsert > 0, "insertManual() must run on the injected I/O dispatcher")
        assertTrue(afterFind > afterInsert, "findActiveById() must use it too")
        assertTrue(afterUpdate > afterFind, "update() must use it too")
        assertTrue(afterDelete > afterUpdate, "softDelete() must use it too")
        assertTrue(afterRestore > afterDelete, "restore() must use it too")
    }

    private val oats = MealComponent(
        name = "Oats",
        naturalUnit = NaturalUnit.PIECE,
        unitCount = 2.0,
        macrosPerUnit = Macronutrients(carbsGrams = 30.0, proteinGrams = 5.0, fatGrams = 3.0),
        gramsPerUnit = 40.0,
        texture = MealTexture.SOFT,
        isDish = false,
        macroSource = MacroSource.MANUAL,
    )
    private val nuts = MealComponent(
        name = "Nuts",
        naturalUnit = NaturalUnit("handful"),
        unitCount = 1.5,
        macrosPerUnit = Macronutrients(carbsGrams = 5.0, proteinGrams = 4.0, fatGrams = 12.0),
        gramsPerUnit = 30.0,
        texture = MealTexture.SOLID,
        isDish = true,
        macroSource = MacroSource.LIBRARY,
    )
    private val toast = MealComponent(
        name = "Toast",
        naturalUnit = NaturalUnit.SLICE,
        unitCount = 2.0,
        macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
        texture = MealTexture.SOLID,
        macroSource = MacroSource.MANUAL,
    )

    @Test
    fun photoRefIsUniquePerMealAndNotPerDatabase() = runTest {
        repository.insertManual(manualReading(id = "meal-1"))
        repository.insertManual(manualReading(id = "meal-2"))
        database.mealQueries.insertPhoto(meal_id = "meal-1", ordinal = 0L, photo_ref = "a.jpg")

        assertFails {
            database.mealQueries.insertPhoto(meal_id = "meal-1", ordinal = 1L, photo_ref = "a.jpg")
        }
        database.mealQueries.insertPhoto(meal_id = "meal-2", ordinal = 0L, photo_ref = "a.jpg")
        assertEquals(listOf("a.jpg"), repository.findActiveById("meal-2")?.photoRefs)
    }

    private fun manualReading(id: String): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = "  Oats & nuts  ",
            components = listOf(oats, nuts),
            source = SourceId.MANUAL,
            portionFactor = 1.5,
            duration = MealDuration.ABOUT_30,
        ),
        eventTime = EventTime(utcEpochMs = BASE_MS, utcOffsetSeconds = 7_200),
        externalId = null,
        updatedAtMs = NOW_MS,
    )

    private fun failMealComponentInserts() {
        driver.execute(
            null,
            "CREATE TRIGGER fail_meal_component_insert BEFORE INSERT ON meal_component " +
                "BEGIN SELECT RAISE(ABORT, 'test'); END;",
            0,
        )
    }

    private fun importedReading(
        id: String,
        externalId: String,
        revision: Long,
        text: String,
    ): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = text,
            components = emptyList(),
            reportedCarbsGrams = 41.0,
            source = SourceId.LOCAL_COMPANION,
        ),
        eventTime = EventTime(utcEpochMs = BASE_MS, utcOffsetSeconds = 7_200),
        externalId = externalId,
        updatedAtMs = NOW_MS,
        sourceRevision = revision,
    )

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }

    private companion object {
        const val BASE_MS = 1_700_000_000_000L
        const val NOW_MS = 1_700_000_001_000L
    }
}
