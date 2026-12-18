package com.ddiary.app.store

import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.data.RequestCacheEntry
import com.ddiary.data.RequestCacheRepository
import com.ddiary.domain.meal.EmptyFoodDefaultsSource
import com.ddiary.mealai.CacheFailureReporter
import com.ddiary.mealai.MealAnalysisCacheEntry
import com.ddiary.mealai.MealAnalysisInput
import com.ddiary.mealai.MealAnalysisMode
import com.ddiary.ui.screen.composer.MealAiResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private val silentReporter = CacheFailureReporter(
    object : Logger {
        override fun log(record: LogRecord) = Unit
    },
    object : IdGenerator {
        override fun nextId(): String = "id"
    },
    { 0L },
)

class MealAiAnalysisAdapterTest {
    private class Rows : RequestCacheRepository {
        val stored = mutableMapOf<String, RequestCacheEntry>()

        override suspend fun insert(entry: RequestCacheEntry) {
            stored[entry.requestHash] = entry
        }

        override suspend fun findByHash(requestHash: String): RequestCacheEntry? = stored[requestHash]

        override suspend fun latestUnsavedSince(sinceMs: Long): RequestCacheEntry? =
            stored.values.filter { it.savedMealId == null && it.createdAtMs >= sinceMs }.maxByOrNull { it.createdAtMs }

        override suspend fun markSaved(requestHash: String, mealId: String) {
            stored[requestHash]?.let { stored[requestHash] = it.copy(savedMealId = mealId) }
        }
    }

    private val entry = MealAnalysisCacheEntry(
        createdAtMs = 5L,
        hash = "h1",
        mode = MealAnalysisMode.LABEL,
        inputText = "oats",
        photoFileRef = "photo.jpg",
        responseJson = "{}",
        providerHost = "api.example.com",
        model = "m1",
    )

    @Test
    fun theCacheAdapterKeepsEveryFieldAndLinksASavedMeal() = runBlocking {
        val cache = RequestCacheMealAnalysisCache(Rows())

        cache.put(entry)
        assertEquals(entry, cache.find("h1"))
        assertEquals(entry, cache.latestUnsaved(0L))

        cache.markSaved("h1", "meal-1")

        assertEquals(entry.copy(savedMealId = "meal-1"), cache.find("h1"))
        assertNull(cache.latestUnsaved(0L))
        assertNull(cache.find("missing"))
    }

    @Test
    fun aRowWithAnUnknownModeIsAMiss() = runBlocking {
        val rows = Rows()
        rows.insert(RequestCacheEntry(1L, "h2", "future", "", null, "{}", "h", "m", null))

        assertNull(RequestCacheMealAnalysisCache(rows).find("h2"))
    }

    @Test
    fun withoutAClientTheAnalysisIsNotReadyAndNothingIsCached() = runBlocking {
        val rows = Rows()
        val adapter = MealAiAnalysisAdapter(
            openClient = { null },
            foodDefaults = EmptyFoodDefaultsSource,
            cache = RequestCacheMealAnalysisCache(rows),
            reporter = silentReporter,
            nowMs = { 0L },
            languageTag = { "en" },
        )

        val response = adapter.analyze(MealAnalysisInput(text = "oats"))

        assertTrue(response is MealAiResponse.NotReady)
        assertTrue(rows.stored.isEmpty())
    }
}
