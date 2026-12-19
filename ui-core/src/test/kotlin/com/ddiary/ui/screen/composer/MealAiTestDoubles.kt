package com.ddiary.ui.screen.composer

import com.ddiary.common.ApiKey
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.TraceId
import com.ddiary.diary.AiAccess
import com.ddiary.diary.AiAvailability
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDraft
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.mealai.MealAiError
import com.ddiary.mealai.MealAnalysisInput
import com.ddiary.mealai.MealAnalysisMetadata
import com.ddiary.mealai.MealAnalysisResult
import com.ddiary.mealai.MealConfidence
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

internal class FakeAiAccess(var state: AiAvailability = AiAvailability.Ready) : AiAccess {
    val agreed = mutableListOf<String>()
    var agreeResult = true

    override val availability: Flow<AiAvailability> = flow { emit(state) }
    override val keySaved: Flow<Boolean> = flowOf(true)

    override suspend fun saveKey(traceId: TraceId, key: ApiKey): SecretStoreResult<Unit> = error("not used")

    override suspend fun removeKey(traceId: TraceId): SecretStoreResult<Unit> = error("not used")

    override suspend fun agreeToConsent(host: String): Boolean {
        agreed += host
        if (agreeResult) state = AiAvailability.Ready
        return agreeResult
    }

    override suspend fun withdrawConsent() = Unit
}

internal class FakeMealAiAnalysis : MealAiAnalysis {
    val inputs = mutableListOf<MealAnalysisInput>()
    val marked = mutableListOf<Pair<String, String>>()
    var gate: CompletableDeferred<Unit>? = null
    var cancelled = false
    var markFailure: Throwable? = null
    var responder: (MealAnalysisInput) -> MealAiResponse = { respond(listOf(eggs())) }

    override suspend fun analyze(input: MealAnalysisInput): MealAiResponse {
        inputs += input
        try {
            gate?.await()
        } catch (e: kotlinx.coroutines.CancellationException) {
            cancelled = true
            throw e
        }
        return responder(input)
    }

    override suspend fun markSaved(requestHash: String, mealId: String) {
        markFailure?.let { throw it }
        marked += requestHash to mealId
    }
}

private var hashCounter = 0

internal fun respond(components: List<MealComponent>, notes: String = "assumed 2 eggs") = MealAiResponse.Done(
    result = MealAnalysisResult.Success(
        draft = MealDraft(name = "Meal", components = components, notes = notes),
        confidence = MealConfidence.MEDIUM,
        metadata = MealAnalysisMetadata("m", 0L, null, null),
    ),
    requestHash = "hash-${hashCounter++}",
    providerName = "Provider",
    model = "model-x",
)

internal fun failed(error: MealAiError) = MealAiResponse.Done(
    MealAnalysisResult.Failure(error),
    requestHash = "failed",
    providerName = "Provider",
    model = "model-x",
)

internal fun eggs(count: Double = 2.0, name: String = "Boiled egg") = MealComponent(
    name = name,
    naturalUnit = NaturalUnit.PIECE,
    unitCount = count,
    macrosPerUnit = Macronutrients(carbsGrams = 0.4, proteinGrams = 6.3, fatGrams = 4.8),
    gramsPerUnit = 50.0,
    macroSource = MacroSource.LLM,
)

/** The harness's controller rebuilt over the same store, with the AI collaborators set. */
internal fun MealControllerHarness.withAi(support: MealAiSupport): MealControllerHarness = MealControllerHarness(
    controller = MealFormController(store, controller.environment.copy(ai = support)),
    store = store,
    mealRepository = mealRepository,
    logger = logger,
    clock = clock,
    favouriteRepository = favouriteRepository,
)
