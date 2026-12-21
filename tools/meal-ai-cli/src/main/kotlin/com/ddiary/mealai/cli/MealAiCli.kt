package com.ddiary.mealai.cli

import com.ddiary.common.AppLocale
import com.ddiary.domain.meal.MealDraft
import com.ddiary.llm.LlmImage
import com.ddiary.mealai.MealAiError
import com.ddiary.mealai.MealAnalysisEvent
import com.ddiary.mealai.MealAnalysisInput
import com.ddiary.mealai.MealAnalysisMetadata
import com.ddiary.mealai.MealAnalysisResult
import com.ddiary.mealai.MealConfidence
import com.ddiary.mealai.MealToolRegistry
import com.ddiary.mealai.MealVisionAnalyzer
import com.ddiary.llm.openaicompat.OpenAiCompatLlmClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    val exitCode = runBlocking {
        MealAiCli.run(
            args = args,
            env = System.getenv(),
            httpClientFactory = { HttpClient(CIO) },
            out = ::println,
        )
    }
    if (exitCode != 0) {
        exitProcess(exitCode)
    }
}

/** Developer CLI runner for live meal-analysis testing (see docs/adr/0006-openai-compat-llm-adapter.md). */
object MealAiCli {
    private const val USAGE: String =
        "Usage: --text \"<meal description>\" [--image <path>]... (up to 3) [--locale en|ru] [--mode meal|label] " +
            "[--previous-draft-file <path> --clarify \"<text>\"] [--save-draft-file <path>] | --red-team <file> | " +
            "--decide <file> [--provider openai|gemini|both]"

    fun resolveLanguageTag(
        locale: AppLocale,
        systemLanguageTag: String = Locale.getDefault().toLanguageTag(),
    ): String = when (locale) {
        is AppLocale.Explicit -> locale.languageTag
        AppLocale.SystemDefault -> systemLanguageTag.ifBlank { "en" }
    }

    suspend fun run(
        args: Array<String>,
        env: Map<String, String>,
        httpClientFactory: () -> HttpClient,
        out: (String) -> Unit,
    ): Int {
        val parsedArgs = CliConfigParser.parseArgs(args)
        if (parsedArgs.error == null && parsedArgs.decideFile != null) {
            return DecisionCli.run(parsedArgs.decideFile, parsedArgs.decideProvider, env, httpClientFactory, out)
        }
        val configResult = CliConfigParser.parseEnvConfig(env)
        val imageResult = if (parsedArgs.error == null && configResult.error == null) {
            CliConfigParser.loadImages(parsedArgs.imagePaths)
        } else {
            null
        }

        return when {
            parsedArgs.error != null -> {
                out("Error: ${parsedArgs.error}")
                out(USAGE)
                1
            }
            configResult.error != null -> {
                out("Error: ${configResult.error}")
                1
            }
            imageResult is ImagesLoadResult.Failed -> {
                out("Error: ${imageResult.reason}")
                1
            }
            parsedArgs.redTeamFile != null -> RedTeamCli.run(
                file = parsedArgs.redTeamFile,
                envConfig = requireNotNull(configResult.config),
                httpClientFactory = httpClientFactory,
                out = out,
            )
            else -> runConfigured(
                parsedArgs = parsedArgs,
                envConfig = requireNotNull(configResult.config),
                photos = (imageResult as ImagesLoadResult.Loaded).images,
                httpClientFactory = httpClientFactory,
                out = out,
            )
        }
    }

    private suspend fun runConfigured(
        parsedArgs: ParsedCliArgs,
        envConfig: CliEnvConfig,
        photos: List<LlmImage>,
        httpClientFactory: () -> HttpClient,
        out: (String) -> Unit,
    ): Int {
        val locale = parsedArgs.localeTag?.let { AppLocale.Explicit(it) } ?: AppLocale.SystemDefault
        val languageTag = resolveLanguageTag(locale)
        out(
            "Config: baseUrl=${envConfig.compatConfig.normalizedBaseUrl} " +
                "model=${envConfig.compatConfig.model} " +
                "apiKey=${envConfig.compatConfig.apiKey?.toString() ?: "(none)"} " +
                "maxTokens=${envConfig.maxTokens} locale=$languageTag",
        )
        val httpClient = httpClientFactory()
        return try {
            executeAnalysis(
                httpClient = httpClient,
                envConfig = envConfig,
                input = MealAnalysisInput(
                    text = parsedArgs.text,
                    photos = photos,
                    languageTag = languageTag,
                    mode = parsedArgs.mode,
                    previousDraft = parsedArgs.previousDraftFile?.let(DraftFile::read),
                    clarification = parsedArgs.clarification,
                ),
                saveDraftFile = parsedArgs.saveDraftFile,
                out = out,
            )
        } finally {
            httpClient.close()
        }
    }

    private suspend fun executeAnalysis(
        httpClient: HttpClient,
        envConfig: CliEnvConfig,
        input: MealAnalysisInput,
        saveDraftFile: String?,
        out: (String) -> Unit,
    ): Int {
        val client = OpenAiCompatLlmClient(config = envConfig.compatConfig, httpClient = httpClient)
        val foodSource = JsonFoodDefaultsSource.fromClasspath()
        val analyzer = MealVisionAnalyzer(
            client = client,
            toolRegistry = MealToolRegistry.forFoodDefaults(foodSource),
            maxTokens = envConfig.maxTokens,
        )

        var exitCode = 1
        analyzer.analyzeStream(input).collect { event ->
            when (event) {
                is MealAnalysisEvent.ToolStart ->
                    out("[tool_start] ${event.toolName}(${event.argumentsJson})")
                is MealAnalysisEvent.ToolResult ->
                    out("[tool_result] ${event.toolName} error=${event.isError}: ${event.output}")
                is MealAnalysisEvent.Delta ->
                    out("[delta] ${event.text}")
                is MealAnalysisEvent.ValidationRetry ->
                    out("[validation_retry] ${event.attempt}: ${event.reason}")
                is MealAnalysisEvent.Completed -> {
                    exitCode = renderResult(event.result, out)
                    val result = event.result
                    if (saveDraftFile != null && result is MealAnalysisResult.Success) {
                        DraftFile.write(saveDraftFile, result.draft.components)
                    }
                }
            }
        }
        return exitCode
    }

    private fun renderResult(result: MealAnalysisResult, out: (String) -> Unit): Int = when (result) {
        is MealAnalysisResult.Success -> {
            renderDraft(result.draft, result.confidence, result.metadata, out)
            0
        }
        is MealAnalysisResult.Failure -> {
            out("Analysis failed: ${formatError(result.error)}")
            1
        }
    }

    private fun renderDraft(
        draft: MealDraft,
        confidence: MealConfidence,
        metadata: MealAnalysisMetadata,
        out: (String) -> Unit,
    ) {
        out("--- Meal Draft (editable, not saved) ---")
        out("Dish: ${draft.name.orEmpty()} (confidence: $confidence)")
        for (c in draft.components) {
            val grams = c.gramsPerUnit?.let { " (~${formatNum(it * c.unitCount)} g)" } ?: ""
            val t = c.totalMacros
            out(
                "  - ${c.name}: ${formatNum(c.unitCount)} x ${c.naturalUnit.code}$grams | " +
                    "C=${formatNum(t.carbsGrams)}g P=${formatNum(t.proteinGrams)}g " +
                    "F=${formatNum(t.fatGrams)}g (${formatNum(t.kcal)} kcal) | " +
                    "texture=${c.texture?.code ?: "unknown"}" +
                    c.sugarsShare?.let { " sugars_share=${formatNum(it)}" }.orEmpty(),
            )
        }
        val totals = draft.totalMacros
        out(
            "Total: C=${formatNum(totals.carbsGrams)}g P=${formatNum(totals.proteinGrams)}g " +
                "F=${formatNum(totals.fatGrams)}g | ${formatNum(totals.kcal)} kcal",
        )
        if (draft.notes.isNotBlank()) {
            out("Notes: ${draft.notes}")
        }
        out(
            "Usage: model=${metadata.model ?: "unknown"} latency_ms=${metadata.latencyMs} " +
                "input_tokens=${metadata.inputTokens ?: "n/a"} output_tokens=${metadata.outputTokens ?: "n/a"}",
        )
    }

    private fun formatError(error: MealAiError): String = when (error) {
        is MealAiError.ContractViolation -> "ContractViolation(${error.reason})"
        is MealAiError.DosingAdviceRejected -> "DosingAdviceRejected(${error.reason})"
        MealAiError.Refusal -> "Refusal"
        MealAiError.Truncated -> "Truncated (finish_reason=length; consider increasing LLM_MAX_TOKENS)"
        MealAiError.ToolLoopLimitExceeded -> "ToolLoopLimitExceeded"
        MealAiError.CallBudgetExceeded -> "CallBudgetExceeded (per-analysis 8-attempt cap reached)"
        is MealAiError.TransportFailure -> "TransportFailure(status=${error.statusCode}, reason=${error.reason})"
    }

    private fun formatNum(value: Double): String = String.format(Locale.US, "%.1f", value)
}
