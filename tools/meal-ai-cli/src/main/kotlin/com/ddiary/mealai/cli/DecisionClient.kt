package com.ddiary.mealai.cli

import com.ddiary.common.ApiKey
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException

internal enum class DecisionProvider(val id: String, val envKey: String, val codec: DecisionCodec, val url: String) {
    OPENAI("openai", "DECISION_OPENAI_API_KEY", OpenAiDecisionCodec, OpenAiDecisionCodec.URL),
    GEMINI("gemini", "DECISION_GEMINI_API_KEY", GeminiDecisionCodec, GeminiDecisionCodec.URL),
    ;

    fun authHeader(key: ApiKey): Pair<String, String> = when (this) {
        OPENAI -> HttpHeaders.Authorization to "Bearer ${key.value}"
        GEMINI -> "x-goog-api-key" to key.value
    }
}

/** One provider's decision endpoint; a failure carries a reason that never holds a response body or a key. */
internal class DecisionClient(
    val provider: DecisionProvider,
    apiKey: ApiKey,
    private val http: HttpClient,
    private val timeoutMs: Long = REQUEST_TIMEOUT_MS,
    private val clockMs: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
) {
    private val authHeader: Pair<String, String> = provider.authHeader(apiKey)

    private val send: suspend (JsonObject, List<DecisionQuestion>) -> Outcome = { body, questions ->
        val response = http.post(provider.url) {
            header(authHeader.first, authHeader.second)
            setBody(TextContent(body.toString(), ContentType.Application.Json))
        }
        val text = response.bodyAsText()
        if (response.status.isSuccess()) decodeBody(text, questions) else Outcome.Failure(statusReason(response, text))
    }

    suspend fun decide(input: DecisionInput, questions: List<DecisionQuestion>): DecisionCall {
        val started = clockMs()
        val body = provider.codec.encode(input, questions)
        val outcome = try {
            withTimeoutOrNull(timeoutMs) { send(body, questions) } ?: Outcome.Failure("timeout after $timeoutMs ms")
        } catch (e: CancellationException) {
            // Ktor may surface our timeout as a plain CancellationException; a cancelled caller still propagates.
            if (!currentCoroutineContext().isActive) throw e
            Outcome.Failure("timeout after $timeoutMs ms")
        } catch (e: IOException) {
            Outcome.Failure("network error (${e::class.simpleName})")
        }
        val latency = clockMs() - started
        return when (outcome) {
            is Outcome.Success -> DecisionCall.Answered(outcome.answers, latency)
            is Outcome.Failure -> DecisionCall.Failed(outcome.reason, latency)
        }
    }

    private fun decodeBody(text: String, questions: List<DecisionQuestion>): Outcome = try {
        Outcome.Success(provider.codec.decode(text, questions))
    } catch (e: DecisionDecodeException) {
        Outcome.Failure("malformed response: ${e.message}")
    }

    private fun statusReason(response: HttpResponse, text: String): String {
        val status = "http ${response.status.value}"
        val code = errorCode(text)
        return if (code == null) status else "$status (code=$code)"
    }

    /** The provider error code, only when it is a short plain token; a blocked Gemini input reports `safety`. */
    private fun errorCode(text: String): String? {
        val root = runCatching { DecisionJson.parseRoot(text) }.getOrNull()
        val code = ((root?.get("error") as? JsonObject)?.get("code") as? JsonPrimitive)?.content
        return code?.takeIf { CODE_PATTERN.matches(it) }
    }

    private sealed interface Outcome {
        data class Success(val answers: DecisionAnswers) : Outcome
        data class Failure(val reason: String) : Outcome
    }

    private companion object {
        const val REQUEST_TIMEOUT_MS: Long = 60_000L
        const val NANOS_PER_MILLI: Long = 1_000_000L
        val CODE_PATTERN = Regex("[A-Za-z0-9_.-]{1,40}")
    }
}
