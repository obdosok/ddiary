package com.ddiary.mealai

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FakeMealAnalysisCacheTest {
    private fun entry(hash: String, createdAtMs: Long, savedMealId: String? = null, json: String = "{}") =
        MealAnalysisCacheEntry(
            createdAtMs = createdAtMs,
            hash = hash,
            mode = MealAnalysisMode.MEAL,
            inputText = "text",
            photoFileRef = null,
            responseJson = json,
            providerHost = "host",
            model = "model",
            savedMealId = savedMealId,
        )

    @Test
    fun putThenFindAndRepeatedHashReplacesTheRow() = runTest {
        val cache = FakeMealAnalysisCache()

        cache.put(entry("a", 1, json = "{\"v\":1}"))
        cache.put(entry("a", 2, json = "{\"v\":2}"))

        assertEquals(1, cache.entries.size)
        assertEquals("{\"v\":2}", cache.find("a")?.responseJson)
        assertNull(cache.find("missing"))
    }

    @Test
    fun keepsOnlyTheNewestTwenty() = runTest {
        val cache = FakeMealAnalysisCache()

        (1..25).forEach { cache.put(entry("h$it", it.toLong())) }

        assertEquals(20, cache.entries.size)
        assertNull(cache.find("h5"))
        assertEquals("h6", cache.find("h6")?.hash)
        assertEquals("h25", cache.find("h25")?.hash)
    }

    @Test
    fun latestUnsavedSkipsSavedAndOlderThanSince() = runTest {
        val cache = FakeMealAnalysisCache()
        cache.put(entry("old", 10))
        cache.put(entry("saved", 30, savedMealId = "m1"))
        cache.put(entry("mid", 20))

        assertEquals("mid", cache.latestUnsaved(sinceMs = 15)?.hash)
        assertEquals("mid", cache.latestUnsaved(sinceMs = 20)?.hash)
        assertNull(cache.latestUnsaved(sinceMs = 21))
    }

    @Test
    fun markSavedHidesTheEntryFromLatestUnsavedAndIgnoresUnknownHashes() = runTest {
        val cache = FakeMealAnalysisCache()
        cache.put(entry("a", 10))

        cache.markSaved("unknown", "m0")
        cache.markSaved("a", "m1")

        assertEquals("m1", cache.find("a")?.savedMealId)
        assertNull(cache.latestUnsaved(sinceMs = 0))
    }
}
