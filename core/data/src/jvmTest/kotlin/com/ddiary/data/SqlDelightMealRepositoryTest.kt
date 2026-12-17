package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.CarbsSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightMealRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val source = SourceId.LOCAL_COMPANION

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun importsActiveMealWithProvenanceReportedMacrosAndOpaqueAnalysis() = runTest {
        val repository = repository()
        val reading = meal(
            id = "id-1",
            externalId = "ext-1",
            revision = 1,
            text = "  beet soup\nwith dill  ",
        ).withExtras(
            reportedProteinGrams = 12.5,
            reportedFatGrams = 3.0,
            carbsSource = CarbsSource.ANCHOR,
            analysis = "Beet soup\nNAME: Beet soup",
        )

        val result = repository.importBatch(listOf(MealImportWrite.Active(reading)))

        assertEquals(MealImportWriteResult(written = 1, ignored = 0), result)
        assertEquals(reading, repository.observeMealsBetween(0, Long.MAX_VALUE).first().single())
        val row = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals("id-1", row.id)
        assertEquals("local_companion", row.source)
        assertEquals("ext-1", row.external_id)
        assertEquals(1, row.source_revision)
        assertEquals(1.0, row.portion_factor)
        assertNull(row.duration_minutes)
        assertNull(row.photo_file_ref)
        assertNull(row.deleted_at_ms)
        assertNull(row.deleted_by)
        assertEquals(41.0, row.reported_carbs_g)
        assertEquals(12.5, row.reported_protein_g)
        assertEquals(3.0, row.reported_fat_g)
        assertEquals("anchor", row.carbs_source)
        assertEquals("Beet soup\nNAME: Beet soup", row.analysis_text)
        assertTrue(database.mealQueries.selectComponentsByMealId("id-1").executeAsList().isEmpty())
    }

    @Test
    fun keepsAbsentAndEmptyAnalysisApartAndNeverFabricatesZeroCarbs() = runTest {
        val repository = repository()
        val absent = meal(
            id = "absent",
            externalId = "ext-absent",
            revision = 1,
        ).withExtras(reportedCarbsGrams = null)
        val empty = meal(
            id = "empty",
            externalId = "ext-empty",
            revision = 1,
        ).withExtras(reportedCarbsGrams = null, analysis = "")

        repository.importBatch(listOf(MealImportWrite.Active(absent), MealImportWrite.Active(empty)))

        val stored = repository.observeMealsBetween(0, Long.MAX_VALUE).first().associateBy { it.id }
        assertNull(stored.getValue("absent").meal.analysis)
        assertNull(stored.getValue("absent").meal.reportedCarbsGrams)
        assertNull(stored.getValue("absent").meal.carbsGrams)
        assertNull(stored.getValue("absent").meal.kcal)
        assertEquals("", stored.getValue("empty").meal.analysis)
        assertNull(stored.getValue("empty").meal.reportedCarbsGrams)
        assertNull(stored.getValue("empty").meal.carbsGrams)
        assertNull(stored.getValue("empty").meal.kcal)
    }

    @Test
    fun storesTextAndReportedGramsVerbatimWithoutRounding() = runTest {
        val repository = repository()
        val rawCarbs = 41.123456789
        val rawProtein = 12.987654321
        val rawFat = 3.456789123
        val text = "  Прием пищи: beets & dill  "

        repository.importBatch(
            listOf(
                MealImportWrite.Active(
                    meal(
                        id = "id-1",
                        externalId = "ext-1",
                        revision = 1,
                        text = text,
                    ).withExtras(
                        reportedCarbsGrams = rawCarbs,
                        reportedProteinGrams = rawProtein,
                        reportedFatGrams = rawFat,
                    ),
                ),
            ),
        )

        val stored = repository.observeMealsBetween(0, Long.MAX_VALUE).first().single()
        assertEquals(text, stored.meal.text)
        assertEquals(rawCarbs, stored.meal.reportedCarbsGrams)
        assertEquals(rawProtein, stored.meal.reportedProteinGrams)
        assertEquals(rawFat, stored.meal.reportedFatGrams)
        val row = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals(rawCarbs, row.reported_carbs_g)
        assertEquals(rawProtein, row.reported_protein_g)
        assertEquals(rawFat, row.reported_fat_g)
    }

    @Test
    fun unknownStoredCarbsSourceReadsAsNotRecordedWhileKeepingGrams() = runTest {
        val repository = repository()
        database.mealQueries.insert(
            id = "id-1",
            timestamp_utc_ms = BASE_MS,
            utc_offset_sec = 0,
            source = source.value,
            external_id = "ext-1",
            source_revision = 1,
            updated_at_ms = NOW_MS,
            deleted_at_ms = null,
            deleted_by = null,
            text = "beet soup",
            portion_factor = 1.0,
            duration_minutes = null,
            photo_file_ref = null,
            reported_carbs_g = 41.0,
            reported_protein_g = null,
            reported_fat_g = null,
            carbs_source = "portion-scaled",
            analysis_text = null,
            search_key = null,
        )

        val stored = repository.observeMealsBetween(0, Long.MAX_VALUE).first().single()

        assertNull(stored.meal.carbsSource)
        assertEquals(41.0, stored.meal.reportedCarbsGrams)
        assertEquals(41.0, stored.meal.carbsGrams)
    }

    @Test
    fun batchDedupKeepsOneRowForTheSameSourceAndExternalId() = runTest {
        val repository = repository()
        val first = meal(id = "id-1", externalId = "ext-1", revision = 1)
        val repeatInBatch = meal(id = "id-2", externalId = "ext-1", revision = 1, text = "later")
        val repeatAcrossBatches = meal(id = "id-3", externalId = "ext-1", revision = 1, text = "latest")

        assertEquals(
            MealImportWriteResult(written = 1, ignored = 1),
            repository.importBatch(listOf(MealImportWrite.Active(first), MealImportWrite.Active(repeatInBatch))),
        )
        assertEquals(
            MealImportWriteResult(written = 0, ignored = 1),
            repository.importBatch(listOf(MealImportWrite.Active(repeatAcrossBatches))),
        )
        val stored = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals("id-1", stored.id)
        assertEquals("beet soup", stored.text)
    }

    @Test
    fun higherRevisionUpdatesInPlaceWhileEqualLowerAndRevisionlessRepeatsAreIgnored() = runTest {
        val repository = repository()
        repository.importBatch(listOf(MealImportWrite.Active(meal(id = "id-1", externalId = "ext-1", revision = 1))))
        val second = meal(
            id = "id-2",
            externalId = "ext-1",
            revision = 2,
            text = "  updated soup  ",
        ).withExtras(
            reportedCarbsGrams = 52.5,
            reportedProteinGrams = 14.0,
            reportedFatGrams = 4.5,
            carbsSource = CarbsSource.LLM,
            analysis = "",
        ).let {
            it.copy(
                meal = it.meal.copy(portionFactor = 1.5, duration = MealDuration.ABOUT_30),
                eventTime = EventTime(utcEpochMs = BASE_MS + 300_000, utcOffsetSeconds = -3_600),
                updatedAtMs = NOW_MS + 1_000,
                photoFileRef = "meals/photo-1.jpg",
            )
        }

        assertEquals(
            MealImportWriteResult(written = 1, ignored = 0),
            repository.importBatch(listOf(MealImportWrite.Active(second))),
        )
        val updated = repository.observeMealsBetween(0, Long.MAX_VALUE).first().single()
        assertEquals("id-1", updated.id)
        assertEquals("  updated soup  ", updated.meal.text)
        assertEquals(52.5, updated.meal.reportedCarbsGrams)
        assertEquals(14.0, updated.meal.reportedProteinGrams)
        assertEquals(4.5, updated.meal.reportedFatGrams)
        assertEquals(CarbsSource.LLM, updated.meal.carbsSource)
        assertEquals("", updated.meal.analysis)
        assertEquals(BASE_MS + 300_000, updated.eventTime.utcEpochMs)
        assertEquals(-3_600, updated.eventTime.utcOffsetSeconds)
        assertEquals(2, updated.sourceRevision)
        assertEquals(NOW_MS + 1_000, updated.updatedAtMs)
        assertEquals(1.0, updated.meal.portionFactor)
        assertNull(updated.meal.duration)
        assertNull(updated.photoFileRef)

        val equal = meal(id = "id-3", externalId = "ext-1", revision = 2, text = "equal")
        val lower = meal(id = "id-4", externalId = "ext-1", revision = 1, text = "lower")
        val revisionless = meal(id = "id-5", externalId = "ext-1", revision = null, text = "revisionless")
        assertEquals(
            MealImportWriteResult(written = 0, ignored = 3),
            repository.importBatch(
                listOf(
                    MealImportWrite.Active(equal),
                    MealImportWrite.Active(lower),
                    MealImportWrite.Active(revisionless),
                ),
            ),
        )
        assertEquals(updated, repository.observeMealsBetween(0, Long.MAX_VALUE).first().single())
    }

    @Test
    fun higherRevisionImportKeepsLocallyChangedPortionFactorAndPhotoFileRef() = runTest {
        val repository = repository()
        repository.importBatch(listOf(MealImportWrite.Active(meal(id = "id-1", externalId = "ext-1", revision = 1))))
        setLocalPortionAndPhoto(id = "id-1", portionFactor = 2.0, photoFileRef = "meals/local-1.jpg")
        val next = meal(id = "id-2", externalId = "ext-1", revision = 2, text = "updated soup").let {
            it.copy(
                meal = it.meal.copy(portionFactor = 0.5, duration = MealDuration.ABOUT_30),
                photoFileRef = "meals/imported-2.jpg",
            )
        }

        assertEquals(
            MealImportWriteResult(written = 1, ignored = 0),
            repository.importBatch(listOf(MealImportWrite.Active(next))),
        )

        val updated = repository.observeMealsBetween(0, Long.MAX_VALUE).first().single()
        assertEquals("id-1", updated.id)
        assertEquals("updated soup", updated.meal.text)
        assertEquals(2, updated.sourceRevision)
        assertEquals(2.0, updated.meal.portionFactor)
        assertNull(updated.meal.duration)
        assertEquals("meals/local-1.jpg", updated.photoFileRef)
    }

    @Test
    fun revisionlessFirstImportInsertsWhileRevisionlessRepeatIsIgnored() = runTest {
        val repository = repository()
        val first = meal(id = "id-1", externalId = "ext-1", revision = null)

        assertEquals(
            MealImportWriteResult(written = 1, ignored = 0),
            repository.importBatch(listOf(MealImportWrite.Active(first))),
        )
        assertEquals(
            MealImportWriteResult(written = 0, ignored = 1),
            repository.importBatch(
                listOf(MealImportWrite.Active(meal(id = "id-2", externalId = "ext-1", revision = null, text = "x"))),
            ),
        )
        assertEquals("id-1", database.mealQueries.selectAllForAudit().executeAsList().single().id)
    }

    @Test
    fun sourceDeletionSoftDeletesKeepsRevisionAndUsesSourceMarker() = runTest {
        val repository = repository()
        repository.importBatch(listOf(MealImportWrite.Active(meal(id = "id-1", externalId = "ext-1", revision = 1))))

        val result = repository.importBatch(listOf(deletion(revision = 2, deletedAtMs = 5_000)))

        assertEquals(MealImportWriteResult(written = 1, ignored = 0), result)
        val raw = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals(5_000, raw.deleted_at_ms)
        assertEquals("source", raw.deleted_by)
        assertEquals(2, raw.source_revision)
        assertEquals(5_000, raw.updated_at_ms)
        assertTrue(repository.observeMealsBetween(0, Long.MAX_VALUE).first().isEmpty())
        assertEquals(
            MealImportWriteResult(written = 0, ignored = 1),
            repository.importBatch(listOf(deletion(revision = 2, deletedAtMs = 6_000))),
        )
        assertEquals(5_000, database.mealQueries.selectAllForAudit().executeAsList().single().deleted_at_ms)
    }

    @Test
    fun sourceDeletionOfAnUnknownRowIsIgnoredWithoutFabricatingAMeal() = runTest {
        val repository = repository()

        val result = repository.importBatch(listOf(deletion(externalId = "missing", revision = 2)))

        assertEquals(MealImportWriteResult(written = 0, ignored = 1), result)
        assertTrue(database.mealQueries.selectAllForAudit().executeAsList().isEmpty())
    }

    @Test
    fun higherRevisionOfASourceDeletedRowBringsItBack() = runTest {
        val repository = repository()
        repository.importBatch(listOf(MealImportWrite.Active(meal(id = "id-1", externalId = "ext-1", revision = 1))))
        repository.importBatch(listOf(deletion(revision = 2, deletedAtMs = 5_000)))
        val correction = meal(
            id = "id-2",
            externalId = "ext-1",
            revision = 3,
            text = "corrected soup",
        ).withExtras(reportedCarbsGrams = 35.0).copy(updatedAtMs = NOW_MS + 2_000)

        val result = repository.importBatch(listOf(MealImportWrite.Active(correction)))

        assertEquals(MealImportWriteResult(written = 1, ignored = 0), result)
        val raw = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals("id-1", raw.id)
        assertEquals("corrected soup", raw.text)
        assertEquals(35.0, raw.reported_carbs_g)
        assertEquals(3, raw.source_revision)
        assertNull(raw.deleted_at_ms)
        assertNull(raw.deleted_by)
        assertEquals("id-1", repository.observeMealsBetween(0, Long.MAX_VALUE).first().single().id)
    }

    @Test
    fun userDeletedMealStaysDeletedAfterHigherRevisionImportAndSourceDeletion() = runTest {
        val repository = repository()
        repository.importBatch(listOf(MealImportWrite.Active(meal(id = "id-1", externalId = "ext-1", revision = 1))))
        markUserDeleted("id-1", deletedAtMs = 5_000)
        val reimport = meal(id = "id-2", externalId = "ext-1", revision = 5, text = "restored?")

        val activeResult = repository.importBatch(listOf(MealImportWrite.Active(reimport)))
        val deleteResult = repository.importBatch(listOf(deletion(revision = 6, deletedAtMs = 7_000)))

        assertEquals(MealImportWriteResult(written = 0, ignored = 1), activeResult)
        assertEquals(MealImportWriteResult(written = 0, ignored = 1), deleteResult)
        val stillDeleted = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals(5_000, stillDeleted.deleted_at_ms)
        assertEquals("user", stillDeleted.deleted_by)
        assertEquals(1, stillDeleted.source_revision)
        assertEquals("beet soup", stillDeleted.text)
        assertTrue(repository.observeMealsBetween(0, Long.MAX_VALUE).first().isEmpty())
    }

    @Test
    fun batchRunsInOneTransactionAndRollsBackOnFailure() = runTest {
        val repository = repository()
        val first = meal(
            id = "duplicate-id",
            externalId = "ext-1",
            revision = 1,
        ).withComponents(listOf(component("Bread")))
        val conflictingId = meal(id = "duplicate-id", externalId = "ext-2", revision = 1)

        val failed = runCatching {
            repository.importBatch(listOf(MealImportWrite.Active(first), MealImportWrite.Active(conflictingId)))
        }.isFailure

        assertTrue(failed)
        assertTrue(database.mealQueries.selectAllForAudit().executeAsList().isEmpty())
        assertTrue(database.mealQueries.selectComponentsByMealId("duplicate-id").executeAsList().isEmpty())
    }

    @Test
    fun observeMealsBetweenIsHalfOpenOrderedAndHidesDeletedRows() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(
                MealImportWrite.Active(
                    meal(id = "before", externalId = "before", revision = 1, utcEpochMs = 999),
                ),
                MealImportWrite.Active(
                    meal(id = "from", externalId = "from", revision = 1, utcEpochMs = 1_000),
                ),
                MealImportWrite.Active(
                    meal(id = "b", externalId = "b", revision = 1, utcEpochMs = 1_500),
                ),
                MealImportWrite.Active(
                    meal(id = "a", externalId = "a", revision = 1, utcEpochMs = 1_500),
                ),
                MealImportWrite.Active(
                    meal(id = "to", externalId = "to", revision = 1, utcEpochMs = 2_000),
                ),
                MealImportWrite.Active(
                    meal(id = "source-deleted", externalId = "sd", revision = 1, utcEpochMs = 1_200),
                ),
                MealImportWrite.Active(
                    meal(id = "user-deleted", externalId = "ud", revision = 1, utcEpochMs = 1_300),
                ),
            ),
        )
        repository.importBatch(listOf(deletion(externalId = "sd", revision = 2)))
        markUserDeleted("user-deleted", deletedAtMs = 6_000)

        val rows = repository.observeMealsBetween(1_000, 2_000).first()

        assertEquals(listOf("from", "a", "b"), rows.map { it.id })
    }

    @Test
    fun observeHasMealsBeforeIsStrictAndIgnoresDeletedRows() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(
                MealImportWrite.Active(
                    meal(id = "active", externalId = "active", revision = 1, utcEpochMs = 2_000),
                ),
                MealImportWrite.Active(
                    meal(id = "source-deleted", externalId = "sd", revision = 1, utcEpochMs = 500),
                ),
                MealImportWrite.Active(
                    meal(id = "user-deleted", externalId = "ud", revision = 1, utcEpochMs = 400),
                ),
            ),
        )
        repository.importBatch(listOf(deletion(externalId = "sd", revision = 2)))
        markUserDeleted("user-deleted", deletedAtMs = 6_000)

        assertFalse(repository.observeHasMealsBefore(1_000).first())
        assertFalse(repository.observeHasMealsBefore(2_000).first())
        assertTrue(repository.observeHasMealsBefore(2_001).first())
    }

    @Test
    fun observeLatestMealsReturnsActiveRowsNewestFirstByTimeThenIdWithLimit() = runTest {
        val repository = repository()
        repository.importBatch(
            listOf(
                MealImportWrite.Active(
                    meal(id = "old", externalId = "old", revision = 1, utcEpochMs = 1_000),
                ),
                MealImportWrite.Active(
                    meal(id = "a-tie", externalId = "a", revision = 1, utcEpochMs = 2_000),
                ),
                MealImportWrite.Active(
                    meal(id = "b-tie", externalId = "b", revision = 1, utcEpochMs = 2_000),
                ),
                MealImportWrite.Active(
                    meal(id = "source-deleted", externalId = "sd", revision = 1, utcEpochMs = 5_000),
                ),
                MealImportWrite.Active(
                    meal(id = "user-deleted", externalId = "ud", revision = 1, utcEpochMs = 6_000),
                ),
            ),
        )
        repository.importBatch(listOf(deletion(externalId = "sd", revision = 2)))
        markUserDeleted("user-deleted", deletedAtMs = 7_000)

        assertEquals(listOf("b-tie", "a-tie"), repository.observeLatestMeals(2).first().map { it.id })
        assertEquals(
            listOf("b-tie", "a-tie", "old"),
            repository.observeLatestMeals(10).first().map { it.id },
        )
    }

    @Test
    fun observeMealsBetweenEmitsAfterAWrite() = runTest {
        val repository = repository()
        val emissions = mutableListOf<List<MealReading>>()
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.observeMealsBetween(1_000, 2_000).take(2).toList(emissions)
        }

        repository.importBatch(
            listOf(MealImportWrite.Active(meal(id = "id-1", externalId = "ext-1", revision = 1, utcEpochMs = 1_500))),
        )
        collector.join()

        assertEquals(2, emissions.size)
        assertEquals(listOf("id-1"), emissions.last().map { it.id })
    }

    @Test
    fun roundsTripsComponentsInOrderAndReplacesThemOnRevisionUpdate() = runTest {
        val repository = repository()
        val bread = MealComponent(
            name = "Whole wheat bread",
            naturalUnit = NaturalUnit.SLICE,
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
            gramsPerUnit = 30.0,
        )
        val apple = MealComponent(
            name = "Apple",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(carbsGrams = 20.0, proteinGrams = 0.5, fatGrams = 0.2),
            gramsPerUnit = null,
        )
        val first = meal(
            id = "id-1",
            externalId = "ext-1",
            revision = 1,
        ).withComponents(listOf(bread, apple))

        repository.importBatch(listOf(MealImportWrite.Active(first)))

        val stored = repository.observeMealsBetween(0, Long.MAX_VALUE).first().single()
        assertEquals(listOf(bread, apple), stored.meal.components)
        val componentRows = database.mealQueries.selectComponentsByMealId("id-1").executeAsList()
        assertEquals(listOf("Whole wheat bread", "Apple"), componentRows.map { it.name })
        assertEquals(listOf(0L, 1L), componentRows.map { it.component_order })
        assertEquals(listOf("slice", "piece"), componentRows.map { it.unit_code })
        assertEquals(listOf(30.0, null), componentRows.map { it.grams_per_unit })
        assertEquals(listOf(null, null), componentRows.map { it.macro_source })
        assertEquals(listOf(0L, 0L), componentRows.map { it.is_dish })

        val update = first.copy(
            id = "id-2",
            sourceRevision = 2,
            meal = first.meal.copy(components = listOf(apple)),
        )
        repository.importBatch(listOf(MealImportWrite.Active(update)))

        val updated = repository.observeMealsBetween(0, Long.MAX_VALUE).first().single()
        assertEquals("id-1", updated.id)
        assertEquals(listOf(apple), updated.meal.components)
        val updatedComponentNames = database.mealQueries.selectComponentsByMealId("id-1")
            .executeAsList()
            .map { it.name }
        assertEquals(listOf("Apple"), updatedComponentNames)
    }

    @Test
    fun importBatchAndRangeReadRunOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightMealRepository(database, dispatcher)

        repository.importBatch(listOf(MealImportWrite.Active(meal(id = "id-1", externalId = "ext-1", revision = 1))))
        val afterImport = dispatcher.dispatchCount
        repository.observeMealsBetween(0, Long.MAX_VALUE).first()

        assertTrue(afterImport > 0, "importBatch() must run on the injected I/O dispatcher")
        assertTrue(dispatcher.dispatchCount > afterImport, "observeMealsBetween() must use it too")
    }

    private fun deletion(
        externalId: String = "ext-1",
        revision: Long? = 2,
        deletedAtMs: Long = 5_000,
    ): MealImportWrite.Deleted = MealImportWrite.Deleted(
        source = source,
        externalId = externalId,
        sourceRevision = revision,
        updatedAtMs = deletedAtMs,
        deletedAtMs = deletedAtMs,
    )

    private fun meal(
        id: String,
        externalId: String,
        revision: Long?,
        text: String = "beet soup",
        utcEpochMs: Long = BASE_MS,
    ): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = text,
            components = emptyList(),
            reportedCarbsGrams = 41.0,
            source = source,
        ),
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 7_200),
        externalId = externalId,
        updatedAtMs = NOW_MS,
        sourceRevision = revision,
    )

    private fun MealReading.withExtras(
        reportedCarbsGrams: Double? = meal.reportedCarbsGrams,
        reportedProteinGrams: Double? = meal.reportedProteinGrams,
        reportedFatGrams: Double? = meal.reportedFatGrams,
        carbsSource: CarbsSource? = meal.carbsSource,
        analysis: String? = meal.analysis,
    ): MealReading = copy(
        meal = meal.copy(
            reportedCarbsGrams = reportedCarbsGrams,
            reportedProteinGrams = reportedProteinGrams,
            reportedFatGrams = reportedFatGrams,
            carbsSource = carbsSource,
            analysis = analysis,
        ),
    )

    private fun MealReading.withComponents(components: List<MealComponent>): MealReading =
        copy(meal = meal.copy(components = components))

    private fun component(name: String): MealComponent = MealComponent(
        name = name,
        naturalUnit = NaturalUnit.SLICE,
        unitCount = 1.0,
        macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
    )

    private fun setLocalPortionAndPhoto(id: String, portionFactor: Double, photoFileRef: String) {
        driver.execute(
            null,
            "UPDATE meal SET portion_factor = $portionFactor, photo_file_ref = '$photoFileRef' WHERE id = '$id'",
            0,
        ).value
    }

    private fun markUserDeleted(id: String, deletedAtMs: Long) {
        driver.execute(
            null,
            "UPDATE meal SET deleted_at_ms = $deletedAtMs, deleted_by = 'user' WHERE id = '$id'",
            0,
        ).value
    }

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }

    private fun TestScope.repository(): SqlDelightMealRepository =
        SqlDelightMealRepository(database, UnconfinedTestDispatcher(testScheduler))

    private companion object {
        const val BASE_MS = 1_700_000_000_000L
        const val NOW_MS = 1_700_000_001_000L
    }
}
