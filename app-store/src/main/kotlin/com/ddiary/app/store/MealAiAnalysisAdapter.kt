package com.ddiary.app.store

import com.ddiary.data.RequestCacheEntry
import com.ddiary.data.RequestCacheRepository
import com.ddiary.domain.meal.FoodDefaultsSource
import com.ddiary.mealai.CacheFailureReporter
import com.ddiary.mealai.CachedMealAnalysis
import com.ddiary.mealai.MealAnalysisCache
import com.ddiary.mealai.MealAnalysisCacheEntry
import com.ddiary.mealai.MealAnalysisInput
import com.ddiary.mealai.MealAnalysisMode
import com.ddiary.mealai.MealToolRegistry
import com.ddiary.mealai.MealVisionAnalyzer
import com.ddiary.ui.screen.composer.MealAiAnalysis
import com.ddiary.ui.screen.composer.MealAiResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The meal form's analyze call: the provider client built from the saved settings and key, `MealVisionAnalyzer`
 * with the read-only food library tool, and the request cache (T04.32, ADR 0006). The input carries the typed
 * text and a refinement's draft only; this adapter adds the app language and nothing else.
 */
internal class MealAiAnalysisAdapter(
    private val openClient: suspend () -> AiClientSetup?,
    private val foodDefaults: FoodDefaultsSource,
    private val cache: MealAnalysisCache,
    private val reporter: CacheFailureReporter,
    private val nowMs: () -> Long,
    private val languageTag: () -> String,
) : MealAiAnalysis {
    override suspend fun analyze(input: MealAnalysisInput): MealAiResponse = withContext(Dispatchers.Default) {
        // Hashing and Base64-encoding up to three photos must not run on the main thread (T04.33).
        val setup = openClient() ?: return@withContext MealAiResponse.NotReady
        val analyzer = MealVisionAnalyzer(setup.client, MealToolRegistry.forFoodDefaults(foodDefaults))
        val outcome = CachedMealAnalysis(analyzer, cache, setup.host, setup.model, reporter, nowMs)
            .analyze(input.copy(languageTag = languageTag()))
        MealAiResponse.Done(outcome.result, outcome.requestHash, setup.providerName, setup.model)
    }

    override suspend fun markSaved(requestHash: String, mealId: String) = cache.markSaved(requestHash, mealId)
}

/** [MealAnalysisCache] over `:core:data`'s generic request store (docs/specs/0002-meal-ai.md). */
internal class RequestCacheMealAnalysisCache(private val repository: RequestCacheRepository) : MealAnalysisCache {
    override suspend fun find(hash: String): MealAnalysisCacheEntry? = repository.findByHash(hash)?.toEntry()

    override suspend fun put(entry: MealAnalysisCacheEntry) = repository.insert(entry.toRow())

    override suspend fun latestUnsaved(sinceMs: Long): MealAnalysisCacheEntry? =
        repository.latestUnsavedSince(sinceMs)?.toEntry()

    override suspend fun markSaved(hash: String, mealId: String) = repository.markSaved(hash, mealId)
}

private fun RequestCacheEntry.toEntry(): MealAnalysisCacheEntry? =
    MealAnalysisMode.entries.firstOrNull { it.code == mode }?.let { analysisMode ->
        MealAnalysisCacheEntry(
            createdAtMs = createdAtMs,
            hash = requestHash,
            mode = analysisMode,
            inputText = inputText,
            photoFileRef = photoFileRef,
            responseJson = responseJson,
            providerHost = providerHost,
            model = model,
            savedMealId = savedMealId,
        )
    }

private fun MealAnalysisCacheEntry.toRow() = RequestCacheEntry(
    createdAtMs = createdAtMs,
    requestHash = hash,
    mode = mode.code,
    inputText = inputText,
    photoFileRef = photoFileRef,
    responseJson = responseJson,
    providerHost = providerHost,
    model = model,
    savedMealId = savedMealId,
)
