package com.ddiary.mealai

import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.domain.meal.MacroSource
import com.ddiary.llm.LlmResponse
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CachedMealAnalysisTest {
    private val cache = FakeMealAnalysisCache()
    private val records = mutableListOf<LogRecord>()
    private val logger = object : Logger {
        override fun log(record: LogRecord) {
            records += record
        }
    }
    private val ids = object : IdGenerator {
        override fun nextId() = "trace-1"
    }

    private val reporter = CacheFailureReporter(logger, ids) { 1_000L }

    private fun wrapper(client: FakeLlmClient, host: String = "api.example.com", store: MealAnalysisCache = cache) =
        CachedMealAnalysis(MealVisionAnalyzer(client), store, host, "m1", reporter) { 1_000L }

    private fun failingCache(
        failure: Throwable,
        onFind: Boolean = false,
        onPut: Boolean = false,
    ) = object : MealAnalysisCache by cache {
        override suspend fun find(hash: String): MealAnalysisCacheEntry? =
            if (onFind) throw failure else cache.find(hash)

        override suspend fun put(entry: MealAnalysisCacheEntry) = if (onPut) throw failure else cache.put(entry)
    }

    private fun eggClient() = FakeLlmClient { LlmResponse(rawOutput = EGG_JSON, model = "m1") }

    @Test
    fun aFreshSuccessIsStoredAndAnIdenticalRequestReadsTheCacheWithoutACall() = runTest {
        val client = eggClient()
        val analysis = wrapper(client)
        val input = MealAnalysisInput(text = "boiled egg")

        val first = analysis.analyze(input)
        val callsAfterFirst = client.requests.size
        val second = analysis.analyze(input)

        assertTrue(callsAfterFirst > 0)
        assertEquals(callsAfterFirst, client.requests.size)
        assertEquals(first.requestHash, second.requestHash)
        val cached = assertIs<MealAnalysisResult.Success>(second.result)
        assertEquals(assertIs<MealAnalysisResult.Success>(first.result).draft, cached.draft)
        assertEquals(MealConfidence.HIGH, cached.confidence)
        assertTrue(cached.draft.components.all { it.macroSource == MacroSource.LLM })
        assertEquals("boiled egg", cache.entries.single().inputText)
    }

    @Test
    fun aFailureIsNotCached() = runTest {
        val client = FakeLlmClient { LlmResponse(rawOutput = "not json") }
        val outcome = wrapper(client).analyze(MealAnalysisInput(text = "egg"))

        assertIs<MealAnalysisResult.Failure>(outcome.result)
        assertTrue(cache.entries.isEmpty())
    }

    @Test
    fun theProviderHostIsPartOfTheKey() = runTest {
        val client = eggClient()
        val input = MealAnalysisInput(text = "boiled egg")
        wrapper(client, "a.example.com").analyze(input)
        val calls = client.requests.size

        wrapper(client, "b.example.com").analyze(input)

        assertTrue(client.requests.size > calls)
        assertEquals(2, cache.entries.size)
    }

    @Test
    fun aRefinementKeysOnThePreviousDraftAndTheClarification() = runTest {
        val client = eggClient()
        val analysis = wrapper(client)
        val first = analysis.analyze(MealAnalysisInput(text = "boiled egg"))
        val previous = assertIs<MealAnalysisResult.Success>(first.result).draft.components
        fun refine(clarification: String) =
            MealAnalysisInput(text = "boiled egg", previousDraft = previous, clarification = clarification)

        val one = analysis.analyze(refine("two eggs"))
        val callsAfterOne = client.requests.size
        val again = analysis.analyze(refine("two eggs"))
        assertEquals(callsAfterOne, client.requests.size)
        val other = analysis.analyze(refine("three eggs"))

        assertTrue(client.requests.size > callsAfterOne)
        assertEquals(one.requestHash, again.requestHash)
        assertTrue(one.requestHash != first.requestHash)
        assertTrue(one.requestHash != other.requestHash)
    }

    @Test
    fun markSavedLinksTheCachedRequestToTheMeal() = runTest {
        val analysis = wrapper(eggClient())
        val hash = analysis.analyze(MealAnalysisInput(text = "boiled egg")).requestHash

        analysis.markSaved(hash, "meal-1")

        assertEquals("meal-1", cache.entries.single().savedMealId)
        assertNull(cache.latestUnsaved(0L))
    }

    @Test
    fun aCorruptCacheEntryCountsAsAMissAndIsReplaced() = runTest {
        val client = eggClient()
        val analysis = wrapper(client)
        val hash = analysis.analyze(MealAnalysisInput(text = "boiled egg")).requestHash
        cache.put(cache.entries.single().copy(responseJson = "{}"))
        val calls = client.requests.size

        val outcome = analysis.analyze(MealAnalysisInput(text = "boiled egg"))

        assertTrue(client.requests.size > calls)
        assertEquals(hash, outcome.requestHash)
        assertIs<MealAnalysisResult.Success>(outcome.result)
    }

    @Test
    fun aFailingCacheReadCountsAsAMissAndIsReportedOnce() = runTest {
        val client = eggClient()
        val store = failingCache(IllegalStateException("meal text: boiled egg"), onFind = true)

        val outcome = wrapper(client, store = store).analyze(MealAnalysisInput(text = "boiled egg"))

        assertIs<MealAnalysisResult.Success>(outcome.result)
        assertTrue(client.requests.isNotEmpty())
        assertEquals(listOf("mealai.cache_read_failed"), records.map { it.eventCode.value })
    }

    @Test
    fun aFailingCacheWriteStillReturnsTheFreshDraftAndReportsOnceWithoutMealText() = runTest {
        val store = failingCache(IllegalStateException("boiled egg"), onPut = true)

        val outcome = wrapper(eggClient(), store = store).analyze(MealAnalysisInput(text = "boiled egg"))

        assertIs<MealAnalysisResult.Success>(outcome.result)
        val record = records.single()
        assertEquals("mealai.cache_write_failed", record.eventCode.value)
        assertTrue(!record.toString().contains("boiled egg", ignoreCase = true), record.toString())
    }

    @Test
    fun cancellationInTheCacheIsRethrownAndNotReported() = runTest {
        val store = failingCache(CancellationException("stop"), onFind = true)

        assertFailsWith<CancellationException> {
            wrapper(eggClient(), store = store).analyze(MealAnalysisInput(text = "boiled egg"))
        }
        assertTrue(records.isEmpty())
    }

    private companion object {
        val EGG_JSON = """
            {"dish_name":"Boiled egg","components":[{"name":"Boiled egg","is_dish":false,"natural_unit":"piece",
            "unit_count":2.0,"carbs_per_unit_g":0.36,"protein_per_unit_g":6.3,"fat_per_unit_g":4.8,"total_grams":100.0}],
            "confidence":"high","notes":"Used egg defaults."}
        """.trimIndent().replace("\n", "")
    }
}
