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
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class MealTextSearchRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val repository = SqlDelightMealRepository(database, UnconfinedTestDispatcher())

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun manualInsertAndUpdateFillUnicodeLoweredSearchKeys() = runTest {
        val manual = manualReading(
            id = "manual-1",
            text = "Борщ Домашний",
            components = listOf(oats.copy(name = "Свёкла"), oats.copy(name = "Лук")),
        )
        repository.insertManual(manual)

        val manualRow = database.mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals("борщ домашний свёкла лук", manualRow.search_key)
        assertEquals(listOf("свёкла", "лук"), componentKeys("manual-1"))

        repository.update(
            manual.copy(
                meal = manual.meal.copy(text = "Oats Bowl", components = listOf(oats.copy(name = "Oats"))),
            ),
        )

        assertEquals("oats bowl oats", database.mealQueries.selectAllForAudit().executeAsList().single().search_key)
        assertEquals(listOf("oats"), componentKeys("manual-1"))
    }

    @Test
    fun importInsertAndUpdateFillUnicodeLoweredSearchKeys() = runTest {
        val imported = importedReading(
            id = "imported-1",
            text = "Imported Овсянка",
            components = listOf(oats.copy(name = "Хлопья")),
        )
        repository.importBatch(listOf(MealImportWrite.Active(imported)))

        assertEquals("imported овсянка хлопья", mealRow("imported-1").search_key)
        assertEquals(listOf("хлопья"), componentKeys("imported-1"))

        val updatedImport = imported.copy(
            meal = imported.meal.copy(text = "Imported Oats", components = listOf(oats.copy(name = "Oats"))),
            sourceRevision = 2,
            updatedAtMs = NOW_MS + 1_000,
        )
        repository.importBatch(listOf(MealImportWrite.Active(updatedImport)))

        assertEquals("imported oats oats", mealRow("imported-1").search_key)
        assertEquals(listOf("oats"), componentKeys("imported-1"))

        repository.importBatch(
            listOf(
                MealImportWrite.Active(
                    importedReading(id = "imported-2", text = "  Beet Soup  ", components = emptyList()),
                ),
            ),
        )
        assertEquals("beet soup", mealRow("imported-2").search_key)
    }

    @Test
    fun searchMealsMatchesUnicodeKeysAndHidesDeletedOrCarblessComponentlessMeals() = runTest {
        repository.insertManual(
            manualReading(
                id = "borscht",
                text = "Борщ с пастой",
                components = listOf(oats.copy(name = "Макароны")),
                timestamp = 1_000,
            ),
        )
        repository.insertManual(
            manualReading(
                id = "beet",
                text = "Beet soup",
                components = listOf(oats.copy(name = "Свёкла")),
                timestamp = 2_000,
            ),
        )
        repository.insertManual(
            manualReading(
                id = "deleted",
                text = "Борщ удалённый",
                components = listOf(oats.copy(name = "Лук")),
                timestamp = 3_000,
            ),
        )
        repository.softDelete("deleted", NOW_MS + 1_000)
        repository.importBatch(
            listOf(
                MealImportWrite.Active(
                    importedReading(
                        id = "imported-no-components",
                        text = "Борщ импортированный",
                        components = emptyList(),
                        timestamp = 4_000,
                    ),
                ),
                MealImportWrite.Active(
                    importedReading(
                        id = "imported-no-carbs",
                        text = "Борщ без углеводов",
                        components = emptyList(),
                        timestamp = 5_000,
                    ).let { it.copy(meal = it.meal.copy(reportedCarbsGrams = null)) },
                ),
            ),
        )

        // An imported meal without components is found by its title when it has reported carbs (Companion history).
        assertEquals(listOf("imported-no-components", "borscht"), repository.searchMeals("борщ", 10).map { it.id })
        assertEquals(listOf("imported-no-components", "borscht"), repository.searchMeals("БОРЩ", 10).map { it.id })
        assertEquals(listOf("beet"), repository.searchMeals("свёкла", 10).map { it.id })
        assertEquals(listOf("beet"), repository.searchMeals("SOUP", 10).map { it.id })
        assertEquals(listOf("borscht"), repository.searchMeals("макароны", 10).map { it.id })
        assertEquals(listOf("Свёкла"), repository.searchMeals("soup", 10).single().meal.components.map { it.name })
        assertTrue(repository.searchMeals("missing", 3).isEmpty())
    }

    @Test
    fun searchMealsReturnsAManualTitleOnlyMealButNotAnImportedOneWithoutCarbs() = runTest {
        repository.insertManual(manualReading(id = "title-only", text = "Борщ без состава", components = emptyList()))
        repository.importBatch(
            listOf(
                MealImportWrite.Active(
                    importedReading(id = "imported", text = "Борщ импорт", components = emptyList())
                        .let { it.copy(meal = it.meal.copy(reportedCarbsGrams = null)) },
                ),
            ),
        )

        val found = repository.searchMeals("БОРЩ", 10)

        assertEquals(listOf("title-only"), found.map { it.id })
        assertTrue(found.single().meal.components.isEmpty())
    }

    @Test
    fun searchMealsOrdersNewestFirstAndLimitsResults() = runTest {
        (1..4).forEach { index ->
            repository.insertManual(
                manualReading(
                    id = "oats-$index",
                    text = "Oats bowl $index",
                    components = listOf(oats),
                    timestamp = index * 1_000L,
                ),
            )
        }

        val limited = repository.searchMeals("oats", 2)

        assertEquals(listOf("oats-4", "oats-3"), limited.map { it.id })
        assertTrue(limited.all { it.meal.components == listOf(oats) })
    }

    @Test
    fun searchAndObserveLoadComponentsForMoreThanFiveHundredMatchingMeals() = runTest {
        val count = 501
        val writes = (1..count).map { index ->
            MealImportWrite.Active(
                importedReading(
                    id = "bulk-$index",
                    text = "Oats bowl $index",
                    components = listOf(oats.copy(name = "Oats $index")),
                    timestamp = BASE_MS + index,
                ),
            )
        }
        assertEquals(count, repository.importBatch(writes).written)

        val searched = repository.searchMeals("oats", count + 10)

        assertEquals(count, searched.size)
        assertTrue(searched.all { it.meal.components.single().name.startsWith("Oats ") })
        val observed = repository.observeMealsMatching("oats").first()
        assertEquals(count, observed.size)
        assertTrue(observed.all { it.meal.components.single().name.startsWith("Oats ") })
    }

    @Test
    fun searchComponentsReturnsNewestUsePerNameKeyNewestFirst() = runTest {
        repository.insertManual(
            manualReading(
                id = "meal-1",
                text = "First",
                components = listOf(
                    oats.copy(name = "Oats", unitCount = 1.0, texture = MealTexture.SOLID),
                    oats.copy(name = "Банан", unitCount = 2.0),
                ),
                timestamp = 1_000,
            ),
        )
        repository.insertManual(
            manualReading(
                id = "meal-2",
                text = "Second",
                components = listOf(
                    oats.copy(name = "oats", unitCount = 3.0, texture = MealTexture.LIQUID),
                    oats.copy(name = "Свёкла", unitCount = 1.5),
                ),
                timestamp = 2_000,
            ),
        )
        repository.insertManual(
            manualReading(
                id = "meal-3",
                text = "Third",
                components = listOf(oats.copy(name = "Oats", unitCount = 4.0)),
                timestamp = 3_000,
            ),
        )
        repository.insertManual(
            manualReading(
                id = "meal-4-deleted",
                text = "Deleted",
                components = listOf(oats.copy(name = "Oats", unitCount = 9.0)),
                timestamp = 4_000,
            ),
        )
        repository.softDelete("meal-4-deleted", NOW_MS + 1_000)
        repository.importBatch(
            listOf(
                MealImportWrite.Active(
                    importedReading(
                        id = "imported",
                        text = "Oats imported without components",
                        components = emptyList(),
                        timestamp = 5_000,
                    ),
                ),
            ),
        )

        val newestOats = repository.searchComponents("OATS", 10).single()
        assertEquals("Oats", newestOats.name)
        assertEquals(4.0, newestOats.unitCount)
        assertEquals(listOf("Oats", "Свёкла"), repository.searchComponents("", 2).map { it.name })
    }

    @Test
    fun searchComponentsMatchesSubstringsLimitAndEmptyQuery() = runTest {
        repository.insertManual(
            manualReading(
                id = "meal-1",
                text = "First",
                components = listOf(oats.copy(name = "Oats"), oats.copy(name = "Банан")),
                timestamp = 1_000,
            ),
        )
        repository.insertManual(
            manualReading(
                id = "meal-2",
                text = "Second",
                components = listOf(oats.copy(name = "Свёкла")),
                timestamp = 2_000,
            ),
        )

        assertEquals(listOf("Свёкла"), repository.searchComponents("СВЁ", 5).map { it.name })
        assertEquals(listOf("Банан"), repository.searchComponents("бан", 5).map { it.name })
        assertEquals(listOf("Свёкла"), repository.searchComponents("", 1).map { it.name })
        assertTrue(repository.searchComponents("missing", 5).isEmpty())
    }

    @Test
    fun observeMealsMatchingOrdersByTimeThenIdIncludesEmptyAndHidesDeleted() = runTest {
        repository.insertManual(
            manualReading(id = "b", text = "Oats B", components = listOf(oats), timestamp = 2_000),
        )
        repository.insertManual(
            manualReading(id = "a", text = "Oats A", components = listOf(oats), timestamp = 2_000),
        )
        repository.insertManual(
            manualReading(
                id = "cyrillic",
                text = "Овсянка с ягодами",
                components = listOf(oats.copy(name = "Свёкла")),
                timestamp = 1_000,
            ),
        )
        repository.insertManual(
            manualReading(id = "deleted", text = "Oats deleted", components = listOf(oats), timestamp = 500),
        )
        repository.softDelete("deleted", NOW_MS + 1_000)
        repository.importBatch(
            listOf(
                MealImportWrite.Active(
                    importedReading(
                        id = "imported",
                        text = "Imported Oats",
                        components = emptyList(),
                        timestamp = 3_000,
                    ),
                ),
            ),
        )

        assertEquals(
            listOf("cyrillic", "a", "b", "imported"),
            repository.observeMealsMatching("").first().map { it.id },
        )
        val cyrillic = repository.observeMealsMatching("ОВСЯНКА").first()
        assertEquals(listOf("cyrillic"), cyrillic.map { it.id })
        assertEquals(listOf("Свёкла"), cyrillic.single().meal.components.map { it.name })
        assertEquals(listOf("cyrillic"), repository.observeMealsMatching("свёкла").first().map { it.id })
        assertEquals(listOf("a", "b", "imported"), repository.observeMealsMatching("oats").first().map { it.id })
    }

    @Test
    fun batchReadsReturnEachMealsPhotoListInOrderOrNone() = runTest {
        val photos = listOf("cover.jpg", "label.jpg", "leftovers.jpg")
        repository.insertManual(
            manualReading(id = "with-photos", text = "Борщ с фото", components = listOf(oats), timestamp = 1_000)
                .copy(photoRefs = photos),
        )
        repository.insertManual(
            manualReading(id = "no-photos", text = "Борщ без фото", components = listOf(oats), timestamp = 2_000),
        )
        val expected = mapOf("with-photos" to photos, "no-photos" to emptyList())

        assertEquals(expected, repository.observeMealsBetween(0, 3_000).first().associate { it.id to it.photoRefs })
        assertEquals(expected, repository.searchMeals("борщ", 10).associate { it.id to it.photoRefs })
    }

    @Test
    fun searchReadsRunOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val dispatched = SqlDelightMealRepository(database, dispatcher)
        dispatched.insertManual(
            manualReading(id = "meal-1", text = "Oats", components = listOf(oats), timestamp = 1_000),
        )
        val afterInsert = dispatcher.dispatchCount

        dispatched.searchMeals("oats", 3)
        val afterSearchMeals = dispatcher.dispatchCount
        dispatched.searchComponents("oats", 3)
        val afterSearchComponents = dispatcher.dispatchCount
        dispatched.observeMealsMatching("oats").first()
        val afterObserve = dispatcher.dispatchCount

        assertTrue(afterSearchMeals > afterInsert, "searchMeals() must run on the injected I/O dispatcher")
        assertTrue(afterSearchComponents > afterSearchMeals, "searchComponents() must use it too")
        assertTrue(afterObserve > afterSearchComponents, "observeMealsMatching() must use it too")
    }

    private fun mealRow(id: String) =
        database.mealQueries.selectAllForAudit().executeAsList().single { it.id == id }

    private fun componentKeys(mealId: String): List<String?> =
        database.mealQueries.selectComponentsByMealId(mealId).executeAsList().map { it.name_key }

    private fun manualReading(
        id: String,
        text: String,
        components: List<MealComponent>,
        timestamp: Long = BASE_MS,
    ): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = text,
            components = components,
            source = SourceId.MANUAL,
            portionFactor = 1.5,
            duration = MealDuration.ABOUT_30,
        ),
        eventTime = EventTime(utcEpochMs = timestamp, utcOffsetSeconds = 3_600),
        externalId = null,
        updatedAtMs = NOW_MS,
    )

    private fun importedReading(
        id: String,
        text: String,
        components: List<MealComponent>,
        timestamp: Long = BASE_MS,
        revision: Long? = 1,
    ): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = text,
            components = components,
            reportedCarbsGrams = 41.0,
            source = SourceId.LOCAL_COMPANION,
        ),
        eventTime = EventTime(utcEpochMs = timestamp, utcOffsetSeconds = 3_600),
        externalId = "ext-$id",
        updatedAtMs = NOW_MS,
        sourceRevision = revision,
    )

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
