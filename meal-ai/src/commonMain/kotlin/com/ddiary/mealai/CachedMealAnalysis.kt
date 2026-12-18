package com.ddiary.mealai

import com.ddiary.common.LogEventCode
import kotlin.coroutines.cancellation.CancellationException

/**
 * [MealVisionAnalyzer] behind the [MealAnalysisCache] (T04.32, docs/specs/0002-meal-ai.md): an identical request
 * (same mode, text, previous draft, clarification, language, photos, provider host and model) returns the
 * cached draft without a client call; a fresh success is stored; failures are never cached. The cache and the
 * analyzer are given for one provider [providerHost] and [model], so the key never holds the API key. A failing
 * cache read counts as a miss and a failing write still returns the fresh draft; each is logged once with an
 * event code and the redacted error only, never meal text (docs/specs/0002-meal-ai.md).
 */
class CachedMealAnalysis(
    private val analyzer: MealVisionAnalyzer,
    private val cache: MealAnalysisCache,
    private val providerHost: String,
    private val model: String,
    private val reporter: CacheFailureReporter,
    private val nowMs: () -> Long,
) {
    suspend fun analyze(input: MealAnalysisInput): CachedMealAnalysisResult {
        val hash = MealRequestHash.of(input.fingerprint(providerHost, model))
        guarded(CACHE_READ_FAILED) { cache.find(hash) }
            ?.let { entry -> entry.toResult(model)?.let { return CachedMealAnalysisResult(it, hash) } }
        val result = analyzer.analyze(input)
        if (result is MealAnalysisResult.Success) {
            guarded(CACHE_WRITE_FAILED) {
                cache.put(
                    MealAnalysisCacheEntry(
                        createdAtMs = nowMs(),
                        hash = hash,
                        mode = input.mode,
                        inputText = input.text.orEmpty(),
                        photoFileRef = null,
                        responseJson = MealDraftJson.encode(result.draft, result.confidence),
                        providerHost = providerHost,
                        model = model,
                    ),
                )
            }
        }
        return CachedMealAnalysisResult(result, hash)
    }

    private suspend fun <T> guarded(code: LogEventCode, block: suspend () -> T): T? =
        runCatching { block() }.fold(onSuccess = { it }, onFailure = { failure ->
            if (failure is CancellationException || failure is Error) throw failure
            reporter.report(code, failure)
            null
        })

    suspend fun markSaved(requestHash: String, mealId: String) = cache.markSaved(requestHash, mealId)

    private companion object {
        val CACHE_READ_FAILED = LogEventCode("mealai.cache_read_failed")
        val CACHE_WRITE_FAILED = LogEventCode("mealai.cache_write_failed")
    }
}

private fun MealAnalysisInput.fingerprint(providerHost: String, model: String) = MealRequestFingerprint(
    mode = mode,
    text = text,
    refinement = previousDraft?.let {
        MealRefinementFingerprint(MealDraftJson.encodeComponents(it), requireNotNull(clarification))
    },
    languageTag = languageTag,
    photos = photos.map { it.bytes },
    providerHost = providerHost,
    model = model,
)

/** The stored draft read through the validator again; an entry that no longer validates counts as a miss. */
private fun MealAnalysisCacheEntry.toResult(model: String): MealAnalysisResult? =
    when (val outcome = MealDraftValidator.parseAndValidate(responseJson, mode)) {
        is DraftValidationOutcome.Valid -> MealAnalysisResult.Success(
            draft = outcome.draft,
            confidence = outcome.confidence,
            metadata = MealAnalysisMetadata(model = model, latencyMs = 0L, inputTokens = null, outputTokens = null),
        )
        is DraftValidationOutcome.Invalid -> null
    }
