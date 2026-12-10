package com.ddiary.mealai.openaicompat

import com.ddiary.domain.ApiKey
import com.ddiary.mealai.LlmClient
import com.ddiary.mealai.LlmRequest
import com.ddiary.mealai.LlmResponse
import com.ddiary.mealai.LlmStreamEvent
import com.ddiary.mealai.LlmTransportException
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.utils.io.readLine
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.io.IOException
import kotlin.time.TimeSource

/**
 * Configuration for [OpenAiCompatLlmClient] (see docs/adr/0006-openai-compat-llm-adapter.md).
 * Works across OpenAI, Anthropic's OpenAI-compatible endpoint, Gemini OpenAI-compat, and local Ollama.
 */
data class OpenAiCompatConfig(
    val baseUrl: String,
    val model: String,
    val apiKey: ApiKey? = null,
    val connectTimeoutMs: Long = DEFAULT_CONNECT_TIMEOUT_MS,
    val requestTimeoutMs: Long = DEFAULT_REQUEST_TIMEOUT_MS,
    val maxRetries: Int = DEFAULT_MAX_RETRIES,
    val initialRetryDelayMs: Long = DEFAULT_INITIAL_RETRY_DELAY_MS,
) {
    val normalizedBaseUrl: String = baseUrl.trim().trimEnd('/')

    init {
        require(normalizedBaseUrl.isNotBlank()) { "baseUrl must not be blank" }
        require(model.isNotBlank()) { "model must not be blank" }
        require(connectTimeoutMs > 0L) { "connectTimeoutMs must be positive" }
        require(requestTimeoutMs > 0L) { "requestTimeoutMs must be positive" }
        require(maxRetries >= 0) { "maxRetries must be non-negative" }
        require(initialRetryDelayMs >= 0L) { "initialRetryDelayMs must be non-negative" }
    }

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS: Long = 15_000L
        const val DEFAULT_REQUEST_TIMEOUT_MS: Long = 60_000L
        const val DEFAULT_MAX_RETRIES: Int = 3
        const val DEFAULT_INITIAL_RETRY_DELAY_MS: Long = 500L
    }
}

/**
 * OpenAI-compatible Ktor [LlmClient] adapter. Does not bundle an HTTP engine; callers inject an [HttpClient].
 * Enforces cross-provider defaults for OpenAI, Anthropic OpenAI-compat, and Ollama (ADR 0006).
 */
class OpenAiCompatLlmClient(
    private val config: OpenAiCompatConfig,
    httpClient: HttpClient,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
) : LlmClient {

    private val client: HttpClient = httpClient.config {
        install(HttpTimeout) {
            connectTimeoutMillis = config.connectTimeoutMs
            requestTimeoutMillis = config.requestTimeoutMs
        }
    }

    private val completionsUrl: String = "${config.normalizedBaseUrl}/chat/completions"

    override suspend fun complete(request: LlmRequest): LlmResponse {
        val body = OpenAiCompatWireCodec.encodeRequest(config.model, request, streaming = false)
        val mark = TimeSource.Monotonic.markNow()
        val result = executePostWithRetries(body, resolveMaxRetries(request.maxAttempts))
        val latencyMs = mark.elapsedNow().inWholeMilliseconds
        return OpenAiCompatWireCodec.decodeCompletion(result.body, config.model, latencyMs, result.attempts)
    }

    override fun stream(request: LlmRequest): Flow<LlmStreamEvent> = channelFlow {
        val body = OpenAiCompatWireCodec.encodeRequest(config.model, request, streaming = true)
        val mark = TimeSource.Monotonic.markNow()
        streamWithRetries(body, mark, resolveMaxRetries(request.maxAttempts))
    }

    private suspend fun ProducerScope<LlmStreamEvent>.streamWithRetries(
        body: String,
        mark: TimeSource.Monotonic.ValueTimeMark,
        effectiveMaxRetries: Int,
    ) {
        var attempt = 0
        var done = false
        while (!done) {
            val attemptsSoFar = attempt + 1
            var streamingStarted = false
            val failure = try {
                client.preparePost(completionsUrl) { applyHeadersAndBody(body) }.execute { response ->
                    ensureSuccessStatus(response, attemptsSoFar)
                    streamingStarted = true
                    emitSseChannel(response, mark, attemptsSoFar)
                }
                done = true
                null
            } catch (e: RetryableTransportException) {
                LlmTransportException(e.statusCode, e.message ?: "Retryable LLM transport failure", e, attemptsSoFar)
            } catch (e: HttpRequestTimeoutException) {
                LlmTransportException(null, "LLM request timed out", e, attemptsSoFar)
            } catch (e: IOException) {
                LlmTransportException(null, "Network failure communicating with LLM provider", e, attemptsSoFar)
            }
            if (failure != null) {
                if (streamingStarted || attempt >= effectiveMaxRetries) {
                    throw failure
                }
                delayFn(backoffDelayMs(attempt))
                attempt++
            }
        }
    }

    private suspend fun ProducerScope<LlmStreamEvent>.emitSseChannel(
        response: HttpResponse,
        mark: TimeSource.Monotonic.ValueTimeMark,
        attempts: Int,
    ) {
        val channel = response.bodyAsChannel()
        val state = OpenAiCompatWireCodec.SseAccumulator(config.model)
        var line = channel.readLine()
        while (line != null) {
            val delta = state.processLine(line)
            if (delta != null) {
                send(delta)
            }
            line = channel.readLine()
        }
        val latencyMs = mark.elapsedNow().inWholeMilliseconds
        for (event in state.finish(latencyMs, attempts)) {
            send(event)
        }
    }

    private fun HttpRequestBuilder.applyHeadersAndBody(body: String) {
        contentType(ContentType.Application.Json)
        val key = config.apiKey
        if (key != null) {
            header(HttpHeaders.Authorization, "Bearer ${key.value}")
        }
        setBody(body)
    }

    private suspend fun executePostWithRetries(body: String, effectiveMaxRetries: Int): PostAttemptResult {
        var attempt = 0
        while (true) {
            val attemptsSoFar = attempt + 1
            val failure = try {
                val response = client.post(completionsUrl) { applyHeadersAndBody(body) }
                ensureSuccessStatus(response, attemptsSoFar)
                return PostAttemptResult(body = response.bodyAsText(), attempts = attemptsSoFar)
            } catch (e: RetryableTransportException) {
                LlmTransportException(e.statusCode, e.message ?: "Retryable LLM transport failure", e, attemptsSoFar)
            } catch (e: HttpRequestTimeoutException) {
                LlmTransportException(null, "LLM request timed out", e, attemptsSoFar)
            } catch (e: IOException) {
                LlmTransportException(null, "Network failure communicating with LLM provider", e, attemptsSoFar)
            }
            if (attempt >= effectiveMaxRetries) {
                throw failure
            }
            delayFn(backoffDelayMs(attempt))
            attempt++
        }
    }

    private fun resolveMaxRetries(requestMaxAttempts: Int?): Int =
        if (requestMaxAttempts == null) {
            config.maxRetries
        } else {
            minOf(config.maxRetries, (requestMaxAttempts - 1).coerceAtLeast(0))
        }

    private fun backoffDelayMs(attempt: Int): Long =
        config.initialRetryDelayMs * (1L shl attempt.coerceAtMost(MAX_BACKOFF_SHIFT))

    private fun ensureSuccessStatus(response: HttpResponse, attempts: Int) {
        val code = response.status.value
        if (code in HTTP_OK_MIN..HTTP_OK_MAX) return
        if (code == HTTP_TOO_MANY_REQUESTS || code in HTTP_SERVER_ERROR_MIN..HTTP_SERVER_ERROR_MAX) {
            throw RetryableTransportException(code, "Retryable HTTP $code from LLM provider")
        }
        throw LlmTransportException(code, "Non-retryable HTTP $code from LLM provider", attempts = attempts)
    }

    private data class PostAttemptResult(
        val body: String,
        val attempts: Int,
    )

    private class RetryableTransportException(
        val statusCode: Int,
        message: String,
    ) : Exception(message)

    private companion object {
        const val HTTP_OK_MIN = 200
        const val HTTP_OK_MAX = 299
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val HTTP_SERVER_ERROR_MIN = 500
        const val HTTP_SERVER_ERROR_MAX = 599
        const val MAX_BACKOFF_SHIFT = 10
    }
}
