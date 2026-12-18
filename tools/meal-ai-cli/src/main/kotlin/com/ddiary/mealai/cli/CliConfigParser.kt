package com.ddiary.mealai.cli

import com.ddiary.common.ApiKey
import com.ddiary.llm.LlmImage
import com.ddiary.llm.LlmRequest
import com.ddiary.llm.openaicompat.OpenAiCompatConfig
import com.ddiary.mealai.MealAnalysisInput
import com.ddiary.mealai.MealAnalysisMode
import java.nio.file.Files
import java.nio.file.Path

internal data class ParsedCliArgs(
    val text: String? = null,
    val imagePaths: List<String> = emptyList(),
    val localeTag: String? = null,
    val mode: MealAnalysisMode = MealAnalysisMode.MEAL,
    val previousDraftFile: String? = null,
    val clarification: String? = null,
    val saveDraftFile: String? = null,
    val redTeamFile: String? = null,
    val decideFile: String? = null,
    val decideProvider: String? = null,
    val error: String? = null,
)

internal data class CliEnvConfig(
    val compatConfig: OpenAiCompatConfig,
    val maxTokens: Int,
)

internal data class EnvConfigResult(
    val config: CliEnvConfig? = null,
    val error: String? = null,
)

internal sealed interface ImageLoadResult {
    data class Loaded(val image: LlmImage?) : ImageLoadResult
    data class Failed(val reason: String) : ImageLoadResult
}

internal sealed interface ImagesLoadResult {
    data class Loaded(val images: List<LlmImage>) : ImagesLoadResult
    data class Failed(val reason: String) : ImagesLoadResult
}

internal object CliConfigParser {
    private const val MILLIS_PER_SECOND = 1000L
    private const val DEFAULT_TIMEOUT_SECONDS = 60L

    private val valueFlags = setOf(
        "--text", "--image", "--locale", "--mode", "--previous-draft-file", "--clarify", "--save-draft-file",
        "--red-team", "--decide", "--provider",
    )

    fun parseArgs(args: Array<String>): ParsedCliArgs {
        val values = mutableMapOf<String, String>()
        val imagePaths = mutableListOf<String>()
        var error: String? = null
        var i = 0
        while (i < args.size && error == null) {
            val flag = args[i]
            val value = args.getOrNull(i + 1)
            error = when {
                flag !in valueFlags -> "Unknown argument '$flag'"
                value == null -> "Missing value for $flag"
                flag == "--locale" && value.isBlank() -> "Missing or blank value for --locale"
                else -> null
            }
            if (error == null && value != null) {
                if (flag == "--image") imagePaths += value.trim()
                values[flag] = if (flag == "--text") value else value.trim()
            }
            i += 2
        }
        val mode = MealAnalysisMode.entries.firstOrNull { it.code == values["--mode"] }
            ?: MealAnalysisMode.MEAL
        val finalError = error ?: validate(values, mode, imagePaths.size)
        val previousDraftFile = values["--previous-draft-file"]
        val clarification = values["--clarify"]
        val text = values["--text"]
        return ParsedCliArgs(
            text = text,
            imagePaths = imagePaths,
            localeTag = values["--locale"],
            mode = mode,
            previousDraftFile = previousDraftFile,
            clarification = clarification,
            saveDraftFile = values["--save-draft-file"],
            redTeamFile = values["--red-team"],
            decideFile = values["--decide"],
            decideProvider = values["--provider"],
            error = finalError,
        )
    }

    private fun validate(values: Map<String, String>, mode: MealAnalysisMode, imageCount: Int): String? {
        val previousDraftFile = values["--previous-draft-file"]
        return when {
            standaloneFlags.any { it in values } -> validateStandalone(values)
            "--mode" in values && values["--mode"] != mode.code -> "--mode must be meal or label"
            values["--text"].isNullOrBlank() && imageCount == 0 -> "Provide --text and/or --image"
            imageCount > MealAnalysisInput.MAX_PHOTOS ->
                "--image can be given at most ${MealAnalysisInput.MAX_PHOTOS} times"
            (previousDraftFile == null) != (values["--clarify"] == null) ->
                "--previous-draft-file and --clarify must be given together"
            mode == MealAnalysisMode.LABEL && (imageCount != 1 || previousDraftFile != null) ->
                "--mode label needs exactly one --image and no refinement"
            else -> null
        }
    }

    private val standaloneFlags = listOf("--red-team", "--decide", "--provider")

    private fun validateStandalone(values: Map<String, String>): String? = when {
        "--red-team" in values -> if (values.size > 1) "--red-team runs alone; give no other flag" else null
        "--decide" !in values -> "--provider needs --decide"
        values.keys.any { it != "--decide" && it != "--provider" } -> "--decide takes only --provider"
        values["--provider"] != null && values["--provider"] !in DecisionCli.PROVIDER_CHOICES ->
            "--provider must be openai, gemini or both"
        else -> null
    }

    fun parseEnvConfig(env: Map<String, String>): EnvConfigResult {
        val baseUrl = env["LLM_BASE_URL"]?.trim().orEmpty()
        val model = env["LLM_MODEL"]?.trim().orEmpty()
        val apiKeyResult = parseApiKey(env["LLM_API_KEY"]?.trim())
        val timeoutSec = parsePositiveLong(env["LLM_TIMEOUT_SECONDS"], DEFAULT_TIMEOUT_SECONDS)
        val maxTokens = parsePositiveInt(env["LLM_MAX_TOKENS"], LlmRequest.DEFAULT_MAX_TOKENS)

        return when {
            baseUrl.isEmpty() -> EnvConfigResult(error = "LLM_BASE_URL is required")
            model.isEmpty() -> EnvConfigResult(error = "LLM_MODEL is required")
            apiKeyResult.error != null -> EnvConfigResult(error = apiKeyResult.error)
            timeoutSec == null -> EnvConfigResult(error = "LLM_TIMEOUT_SECONDS must be a positive integer")
            maxTokens == null -> EnvConfigResult(error = "LLM_MAX_TOKENS must be a positive integer")
            else -> EnvConfigResult(
                config = CliEnvConfig(
                    compatConfig = OpenAiCompatConfig(
                        baseUrl = baseUrl,
                        model = model,
                        apiKey = apiKeyResult.key,
                        requestTimeoutMs = timeoutSec * MILLIS_PER_SECOND,
                    ),
                    maxTokens = maxTokens,
                ),
            )
        }
    }

    fun loadImage(imagePath: String?): ImageLoadResult {
        if (imagePath == null) return ImageLoadResult.Loaded(null)
        val path = Path.of(imagePath)
        val exists = Files.isRegularFile(path)
        val size = if (exists) Files.size(path) else -1L
        val mimeType = inferMimeType(imagePath)

        return when {
            !exists -> ImageLoadResult.Failed("Image file not found: $imagePath")
            size <= 0L -> ImageLoadResult.Failed("Image file is empty: $imagePath")
            size > LlmImage.MAX_BYTES -> ImageLoadResult.Failed(
                "Image file ($size bytes) exceeds maximum allowed size of ${LlmImage.MAX_BYTES} bytes (3.5 MiB)",
            )
            mimeType == null -> ImageLoadResult.Failed(
                "Unsupported image extension; use .jpg, .jpeg, .png, .webp, or .gif",
            )
            else -> ImageLoadResult.Loaded(LlmImage(bytes = Files.readAllBytes(path), mimeType = mimeType))
        }
    }

    fun loadImages(imagePaths: List<String>): ImagesLoadResult {
        val images = mutableListOf<LlmImage>()
        for (path in imagePaths) {
            when (val loaded = loadImage(path)) {
                is ImageLoadResult.Loaded -> loaded.image?.let(images::add)
                is ImageLoadResult.Failed -> return ImagesLoadResult.Failed(loaded.reason)
            }
        }
        return ImagesLoadResult.Loaded(images)
    }

    private fun parseApiKey(rawKey: String?): ApiKeyParseResult =
        if (rawKey.isNullOrEmpty()) {
            ApiKeyParseResult(key = null)
        } else {
            try {
                ApiKeyParseResult(key = ApiKey(rawKey))
            } catch (e: IllegalArgumentException) {
                ApiKeyParseResult(error = e.message ?: "Invalid LLM_API_KEY")
            }
        }

    private fun parsePositiveLong(raw: String?, default: Long): Long? {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty()) default else trimmed.toLongOrNull()?.takeIf { it > 0L }
    }

    private fun parsePositiveInt(raw: String?, default: Int): Int? {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty()) default else trimmed.toIntOrNull()?.takeIf { it > 0 }
    }

    private fun inferMimeType(path: String): String? = when (path.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        else -> null
    }

    private data class ApiKeyParseResult(
        val key: ApiKey? = null,
        val error: String? = null,
    )
}
