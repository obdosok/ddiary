package com.ddiary.mealai

/**
 * [MealVisionAnalyzer] behind the [MealAnalysisCache] (T04.32, docs/specs/0002-meal-ai.md): an identical request
 * (same mode, text, previous draft, clarification, photo, provider host and model) returns the cached draft without
 * a client call; a fresh success is stored; failures are never cached. The cache and the analyzer are given for one
 * provider [providerHost] and [model], so the key never holds the API key.
 */
class CachedMealAnalysis(
    private val analyzer: MealVisionAnalyzer,
    private val cache: MealAnalysisCache,
    private val providerHost: String,
    private val model: String,
    private val nowMs: () -> Long,
) {
    suspend fun analyze(input: MealAnalysisInput): CachedMealAnalysisResult {
        val hash = MealRequestHash.of(input.fingerprint(providerHost, model))
        cache.find(hash)?.let { entry -> entry.toResult(model)?.let { return CachedMealAnalysisResult(it, hash) } }
        val result = analyzer.analyze(input)
        if (result is MealAnalysisResult.Success) {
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
        return CachedMealAnalysisResult(result, hash)
    }

    suspend fun markSaved(requestHash: String, mealId: String) = cache.markSaved(requestHash, mealId)
}

private fun MealAnalysisInput.fingerprint(providerHost: String, model: String) = MealRequestFingerprint(
    mode = mode,
    text = text,
    refinement = previousDraft?.let {
        MealRefinementFingerprint(MealDraftJson.encodeComponents(it), requireNotNull(clarification))
    },
    photoBytes = photo?.bytes,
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
