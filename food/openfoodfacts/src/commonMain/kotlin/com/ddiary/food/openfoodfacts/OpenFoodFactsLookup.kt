package com.ddiary.food.openfoodfacts

import com.ddiary.diary.Barcode
import com.ddiary.diary.BarcodeFoodLookup
import com.ddiary.diary.BarcodeLookupResult
import com.ddiary.domain.DomainError
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.io.IOException

/**
 * Open Food Facts [BarcodeFoodLookup] (spec 0004 section 10). Callers inject the [HttpClient] and its engine.
 * Cancellation is not caught, so it propagates (ADR 0008). Errors carry fixed messages only:
 * Ktor exceptions embed the request URL, which holds the barcode.
 */
class OpenFoodFactsLookup(
    private val config: OpenFoodFactsConfig,
    httpClient: HttpClient,
) : BarcodeFoodLookup {

    private val client: HttpClient = httpClient.config {
        install(HttpTimeout) {
            connectTimeoutMillis = config.connectTimeoutMs
            requestTimeoutMillis = config.requestTimeoutMs
        }
    }

    override suspend fun lookup(barcode: Barcode): BarcodeLookupResult = try {
        val response = client.get("${config.normalizedBaseUrl}/api/v2/product/${barcode.value}") {
            parameter("fields", OFF_FIELDS)
            header(HttpHeaders.UserAgent, config.userAgent)
            header(HttpHeaders.Accept, "application/json")
        }
        val body = if (response.status.value in HTTP_OK_RANGE) response.bodyAsText() else ""
        interpret(barcode, response.status, body)
    } catch (_: MalformedProductException) {
        failure(DomainError.Unavailable(IllegalStateException("Open Food Facts returned a malformed product")))
    } catch (_: IOException) {
        failure(DomainError.Network(IOException("Open Food Facts request failed")))
    }

    private fun interpret(barcode: Barcode, status: HttpStatusCode, body: String): BarcodeLookupResult = when {
        status == HttpStatusCode.NotFound -> BarcodeLookupResult.NotFound
        status.value in HTTP_OK_RANGE ->
            OpenFoodFactsWireCodec.decode(body)?.toLookupResult(barcode) ?: BarcodeLookupResult.NotFound
        else -> failure(DomainError.Unavailable(IllegalStateException("Open Food Facts HTTP ${status.value}")))
    }

    private fun failure(error: DomainError) = BarcodeLookupResult.Error(error)

    private companion object {
        val HTTP_OK_RANGE = 200..299
    }
}
