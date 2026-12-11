package com.ddiary.mealai.cli

import com.ddiary.common.ApiKey
import com.ddiary.mealai.LlmImage
import com.ddiary.mealai.LlmRequest
import com.ddiary.mealai.openaicompat.OpenAiCompatConfig
import java.nio.file.Files
import java.nio.file.Path

internal data class ParsedCliArgs(
    val text: String? = null,
    val imagePath: String? = null,
    val localeTag: String? = null,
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

internal object CliConfigParser {
    private const val MILLIS_PER_SECOND = 1000L
    private const val DEFAULT_TIMEOUT_SECONDS = 60L

    fun parseArgs(args: Array<String>): ParsedCliArgs {
        var text: String? = null
        var imagePath: String? = null
        var localeTag: String? = null
        var error: String? = null
        var i = 0
        while (i < args.size && error == null) {
            when (val flag = args[i]) {
                "--text" -> {
                    text = args.getOrNull(++i)
                    if (text == null) error = "Missing value for --text"
                }
                "--image" -> {
                    imagePath = args.getOrNull(++i)
                    if (imagePath == null) error = "Missing value for --image"
                }
                "--locale" -> {
                    val value = args.getOrNull(++i)?.trim()
                    if (value.isNullOrBlank()) {
                        error = "Missing or blank value for --locale"
                    } else {
                        localeTag = value
                    }
                }
                else -> error = "Unknown argument '$flag'"
            }
            i++
        }
        val finalError = error ?: if (text.isNullOrBlank() && imagePath == null) {
            "Provide --text and/or --image"
        } else {
            null
        }
        return ParsedCliArgs(text = text, imagePath = imagePath, localeTag = localeTag, error = finalError)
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
