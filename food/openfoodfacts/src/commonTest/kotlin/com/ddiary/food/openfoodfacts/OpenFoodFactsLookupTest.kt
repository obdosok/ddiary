package com.ddiary.food.openfoodfacts

import com.ddiary.diary.Barcode
import com.ddiary.diary.BarcodeLookupResult
import com.ddiary.domain.DomainError
import com.ddiary.domain.meal.Macronutrients
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenFoodFactsLookupTest {
    private val code = Barcode("5449000000996")

    private fun lookup(handler: MockRequestHandler): OpenFoodFactsLookup =
        OpenFoodFactsLookup(OpenFoodFactsConfig(), HttpClient(MockEngine(handler)))

    private fun MockRequestHandleScope.respondJson(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))

    private fun json(body: String, status: HttpStatusCode = HttpStatusCode.OK): MockRequestHandler =
        { respondJson(body, status) }

    private fun product(
        name: String = "\"Cola\"",
        nutriments: String = """{"carbohydrates_100g": 10.6, "proteins_100g": 0, "fat_100g": 0.1}""",
        extra: String = "",
    ) = """{"status":1,"product":{"product_name":$name,"brands":"Acme, Other","nutriments":$nutriments$extra}}"""

    private suspend fun result(body: String) = lookup(json(body)).lookup(code)

    @Test
    fun validProductIsFoundWithRecomputedKcalAndNoProviderEnergy() = runTest {
        val withEnergy = """{"carbohydrates_100g": 10.6, "proteins_100g": 0, "fat_100g": 0.1,
            "energy-kcal_100g": 9999}"""
        val serving = ",\"serving_quantity\":\"330\""
        val found = assertIs<BarcodeLookupResult.Found>(result(product(nutriments = withEnergy, extra = serving)))
        assertEquals(Macronutrients(10.6, 0.0, 0.1), found.product.per100g)
        assertEquals(10.6 * 4 + 0.1 * 9, found.product.per100g.kcal)
        assertEquals("Cola", found.product.name)
        assertEquals("Acme", found.product.brand)
        assertEquals(330.0, found.product.servingSizeGrams)
        assertEquals("Open Food Facts", found.product.provider)
    }

    @Test
    fun requestCarriesBarcodeFixedFieldsAndGenericUserAgentOnly() = runTest {
        var captured: HttpRequestData? = null
        val client = lookup { request ->
            captured = request
            respondJson(product())
        }
        client.lookup(code)
        val request = captured!!
        assertEquals("/api/v2/product/5449000000996", request.url.encodedPath)
        assertEquals(setOf("fields"), request.url.parameters.names())
        assertEquals(OFF_FIELDS, request.url.parameters["fields"])
        assertEquals("ddiary", request.headers[HttpHeaders.UserAgent])
        assertNull(request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun missingMacrosAreIncompleteNeverZero() = runTest {
        val noFat = """{"carbohydrates_100g": 5, "proteins_100g": 1}"""
        val nullCarbs = """{"carbohydrates_100g": null, "proteins_100g": 1, "fat_100g": 1}"""
        assertEquals(BarcodeLookupResult.Incomplete, result(product(nutriments = noFat)))
        assertEquals(BarcodeLookupResult.Incomplete, result(product(nutriments = nullCarbs)))
        assertEquals(BarcodeLookupResult.Incomplete, result("""{"status":1,"product":{"product_name":"X"}}"""))
    }

    @Test
    fun negativeOrNonFiniteValuesAreErrors() = runTest {
        for (bad in listOf("-1", "\"NaN\"", "\"Infinity\"", "1e999")) {
            val nutriments = """{"carbohydrates_100g": $bad, "proteins_100g": 1, "fat_100g": 1}"""
            assertIs<BarcodeLookupResult.Error>(result(product(nutriments = nutriments)), bad)
        }
    }

    private suspend fun sugarsOf(sugars: String?, carbs: String = "10"): Double? {
        val extra = sugars?.let { ""","sugars_100g": $it""" }.orEmpty()
        val nutriments = """{"carbohydrates_100g": $carbs, "proteins_100g": 1, "fat_100g": 1$extra}"""
        return assertIs<BarcodeLookupResult.Found>(result(product(nutriments = nutriments))).product.sugarsPer100g
    }

    @Test
    fun sugarsAreReadFromSugars100gAsNumberOrNumericString() = runTest {
        assertEquals(4.5, sugarsOf("4.5"))
        assertEquals(4.5, sugarsOf("\"4.5\""))
        assertEquals(0.0, sugarsOf("0"))
    }

    @Test
    fun missingOrBadSugarsAreUnknownAndTheProductIsStillFound() = runTest {
        assertNull(sugarsOf(null))
        assertNull(sugarsOf("null"))
        assertNull(sugarsOf("-1"))
        assertNull(sugarsOf("\"NaN\""))
        assertNull(sugarsOf("1e999"))
        assertNull(sugarsOf("\"lots\""))
        assertNull(sugarsOf("{}"))
    }

    @Test
    fun sugarsAboveCarbsAreUnknownBeyondHalfAGramAndCappedWithin() = runTest {
        assertNull(sugarsOf("10.6"))
        assertEquals(10.0, sugarsOf("10.4"))
    }

    @Test
    fun sumAboveHundredGramsIsAnError() = runTest {
        val nutriments = """{"carbohydrates_100g": 70, "proteins_100g": 20, "fat_100g": 20}"""
        val error = assertIs<BarcodeLookupResult.Error>(result(product(nutriments = nutriments)))
        assertIs<DomainError.Validation>(error.error)
    }

    @Test
    fun malformedJsonOrShapeIsAnError() = runTest {
        val wrongTypes = listOf("""{"product_name":123}""", """{"brands":{}}""", """{"serving_quantity":[]}""")
            .map { """{"status":1,"product":$it}""" }
        val lots = """{"carbohydrates_100g": "lots", "proteins_100g": 1, "fat_100g": 1}"""
        val shapes = listOf("not json", "[]", """{"status":1}""", """{"product":[]}""", product(nutriments = "[]"),
            product(nutriments = lots))
        for (body in wrongTypes + shapes) {
            val error = assertIs<BarcodeLookupResult.Error>(result(body), body)
            assertIs<DomainError.Unavailable>(error.error)
        }
    }

    @Test
    fun notFoundIsNotAnError() = runTest {
        val body = """{"status":0,"status_verbose":"product not found"}"""
        assertEquals(BarcodeLookupResult.NotFound, lookup(json(body, HttpStatusCode.NotFound)).lookup(code))
        assertEquals(BarcodeLookupResult.NotFound, result(body))
    }

    @Test
    fun statusZeroIsNotFoundEvenWithAProductObject() = runTest {
        assertEquals(BarcodeLookupResult.NotFound, result(product().replace("\"status\":1", "\"status\":0")))
    }

    @Test
    fun emptyNameFallsBackToBrandAndNoNameNorBrandIsIncomplete() = runTest {
        val macros = """{"carbohydrates_100g": 5, "proteins_100g": 1, "fat_100g": 1}"""
        val branded = assertIs<BarcodeLookupResult.Found>(result(product(name = "\" \"", nutriments = macros)))
        assertEquals("Acme", branded.product.name)
        val anonymous = """{"status":1,"product":{"product_name":"","nutriments":$macros}}"""
        assertEquals(BarcodeLookupResult.Incomplete, result(anonymous))
    }

    @Test
    fun blankServingQuantityIsMissingNotMalformed() = runTest {
        val found = assertIs<BarcodeLookupResult.Found>(result(product(extra = ",\"serving_quantity\":\"\"")))
        assertNull(found.product.servingSizeGrams)
    }

    @Test
    fun serverErrorsAreUnavailableWithoutBarcodeInTheMessage() = runTest {
        val failing = lookup { respondError(HttpStatusCode.InternalServerError) }
        val error = assertIs<BarcodeLookupResult.Error>(failing.lookup(code))
        assertIs<DomainError.Unavailable>(error.error)
        assertTrue(!error.error.cause!!.message!!.contains(code.value))
    }

    @Test
    fun timeoutAndIoFailureAreNetworkErrorsWithoutTheUrl() = runTest {
        val timeout = lookup { throw HttpRequestTimeoutException("https://x/${code.value}", 10L) }.lookup(code)
        val io = lookup { throw kotlinx.io.IOException("connect to ${code.value} failed") }.lookup(code)
        for (r in listOf(timeout, io)) {
            val error = assertIs<BarcodeLookupResult.Error>(r)
            assertIs<DomainError.Network>(error.error)
            assertTrue(!error.error.cause!!.message!!.contains(code.value))
        }
    }

    @Test
    fun hangingRequestHitsTheConfiguredTimeoutAsNetworkError() = runTest {
        val config = OpenFoodFactsConfig(requestTimeoutMs = 50)
        val hanging = OpenFoodFactsLookup(config, HttpClient(MockEngine { delay(60_000); respondJson(product()) }))
        val error = assertIs<BarcodeLookupResult.Error>(hanging.lookup(code))
        assertIs<DomainError.Network>(error.error)
        assertTrue(!error.error.cause!!.message!!.contains(code.value))
    }

    @Test
    fun injectionLikeNameIsKeptAsPlainTextWithControlsRemoved() = runTest {
        val name = "\"  \\u202E<img src=x onerror=alert(1)>\\u0000 {{template}} ../../etc/passwd  \""
        val found = assertIs<BarcodeLookupResult.Found>(result(product(name = name)))
        assertEquals("<img src=x onerror=alert(1)> {{template}} ../../etc/passwd", found.product.name)
    }

    @Test
    fun overlongNameIsCapped() = runTest {
        val found = assertIs<BarcodeLookupResult.Found>(result(product(name = "\"${"a".repeat(500)}\"")))
        assertEquals(120, found.product.name.length)
    }

    @Test
    fun cancellationIsRethrown() = runTest {
        assertFailsWith<CancellationException> { lookup { throw CancellationException("cancelled") }.lookup(code) }
    }
}
