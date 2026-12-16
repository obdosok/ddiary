package com.ddiary.ingest.localevents

import com.ddiary.domain.DomainError
import com.ddiary.domain.PullResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LocalEventsSourcePinningTest {

    private val otherSourceId = "00000000-0000-4000-8000-000000000002"

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun glucoseEvent(id: String): String =
        """{"seq":1,"id":"$id","revision":1,"type":"glucose",""" +
            """"occurred_at":"2026-07-26T18:17:00.000Z",""" +
            """"received_at":"2026-07-29T13:05:33.352Z","deleted":false,""" +
            """"value":7.0,"unit":"mmol/L","source":"libre_ble"}"""

    private fun sourceWithResponses(
        responsesByAfter: Map<Long, Pair<HttpStatusCode, String>>,
        requestedUrls: MutableList<String> = mutableListOf(),
        resolver: RecordingOffsetResolver = RecordingOffsetResolver(),
    ): LocalEventsSource {
        val engine = MockEngine { request ->
            requestedUrls += request.url.toString()
            val after = request.url.parameters["after"]!!.toLong()
            val (status, body) = responsesByAfter.getValue(after)
            respond(content = body, status = status, headers = jsonHeaders())
        }
        return LocalEventsSource(HttpClient(engine), resolver)
    }

    @Test
    fun firstSuccessfulPagePinsTheSourceIdInTheNextCursor() = runTest {
        val requestedUrls = mutableListOf<String>()
        val source = sourceWithResponses(
            responsesByAfter = mapOf(
                0L to (
                    HttpStatusCode.OK to pageJson(
                        nextAfter = 1052,
                        hasMore = true,
                        events = listOf(glucoseEvent("g:1")),
                    )
                    ),
            ),
            requestedUrls = requestedUrls,
        )

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch

        assertEquals(listOf("http://127.0.0.1:29863/api/v1/events?after=0&limit=500"), requestedUrls)
        assertEquals(LocalEventsCursor(after = 1052, pinnedSourceId = TEST_SOURCE_ID), page.nextCursor)
        assertTrue(page.hasMore)
        assertEquals("g:1", page.events.single().externalId)
    }

    @Test
    fun sameSourceIdReturnsANormalPageAndKeepsThePin() = runTest {
        val requestedUrls = mutableListOf<String>()
        val source = sourceWithResponses(
            responsesByAfter = mapOf(
                1052L to (
                    HttpStatusCode.OK to pageJson(
                        nextAfter = 1054,
                        hasMore = false,
                        sourceId = TEST_SOURCE_ID,
                    )
                    ),
            ),
            requestedUrls = requestedUrls,
        )

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(
            source.fetchSince(LocalEventsCursor(after = 1052, pinnedSourceId = TEST_SOURCE_ID)),
        ).batch

        assertEquals(listOf("http://127.0.0.1:29863/api/v1/events?after=1052&limit=500"), requestedUrls)
        assertEquals(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID), page.nextCursor)
        assertTrue(page.events.isEmpty())
    }

    @Test
    fun changedSourceIdReturnsNewSourceInstallationWithoutMappingEvents() = runTest {
        val requestedUrls = mutableListOf<String>()
        val resolver = RecordingOffsetResolver()
        val source = sourceWithResponses(
            responsesByAfter = mapOf(
                1052L to (
                    HttpStatusCode.OK to pageJson(
                        nextAfter = 1054,
                        hasMore = true,
                        events = listOf(glucoseEvent("g:1")),
                        sourceId = otherSourceId,
                    )
                    ),
            ),
            requestedUrls = requestedUrls,
            resolver = resolver,
        )

        val result = source.fetchSince(LocalEventsCursor(after = 1052, pinnedSourceId = TEST_SOURCE_ID))

        assertSame(PullResult.NewSourceInstallation, result)
        assertEquals(listOf("http://127.0.0.1:29863/api/v1/events?after=1052&limit=500"), requestedUrls)
        assertTrue(resolver.requestedInstants.isEmpty())
    }

    @Test
    fun goneWithSameSourceIdRestartsFromProbeAfterZeroAndKeepsThePin() = runTest {
        val requestedUrls = mutableListOf<String>()
        val source = sourceWithResponses(
            responsesByAfter = mapOf(
                1054L to (HttpStatusCode.Gone to """{"error":"gone","message":"pruned"}"""),
                0L to (
                    HttpStatusCode.OK to pageJson(
                        nextAfter = 1052,
                        hasMore = true,
                        events = listOf(glucoseEvent("g:1")),
                        sourceId = TEST_SOURCE_ID,
                    )
                    ),
            ),
            requestedUrls = requestedUrls,
        )

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(
            source.fetchSince(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID)),
        ).batch

        assertEquals(
            listOf(
                "http://127.0.0.1:29863/api/v1/events?after=1054&limit=500",
                "http://127.0.0.1:29863/api/v1/events?after=0&limit=500",
            ),
            requestedUrls,
        )
        assertEquals(LocalEventsCursor(after = 1052, pinnedSourceId = TEST_SOURCE_ID), page.nextCursor)
        assertTrue(page.hasMore)
        assertEquals("g:1", page.events.single().externalId)
        assertEquals(0, page.skipped)
    }

    @Test
    fun goneWithDifferentSourceIdReturnsNewSourceInstallation() = runTest {
        val requestedUrls = mutableListOf<String>()
        val source = sourceWithResponses(
            responsesByAfter = mapOf(
                1054L to (HttpStatusCode.Gone to """{"error":"gone","message":"pruned"}"""),
                0L to (
                    HttpStatusCode.OK to pageJson(
                        nextAfter = 1052,
                        hasMore = true,
                        events = listOf(glucoseEvent("g:1")),
                        sourceId = otherSourceId,
                    )
                    ),
            ),
            requestedUrls = requestedUrls,
        )

        val result = source.fetchSince(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID))

        assertSame(PullResult.NewSourceInstallation, result)
        assertEquals(
            listOf(
                "http://127.0.0.1:29863/api/v1/events?after=1054&limit=500",
                "http://127.0.0.1:29863/api/v1/events?after=0&limit=500",
            ),
            requestedUrls,
        )
    }

    @Test
    fun goneOnTheProbeItselfReturnsATypedErrorAndNeverResetsTheCursor() = runTest {
        val requestedUrls = mutableListOf<String>()
        val source = sourceWithResponses(
            responsesByAfter = mapOf(
                1054L to (HttpStatusCode.Gone to """{"error":"gone"}"""),
                0L to (HttpStatusCode.Gone to """{"error":"gone"}"""),
            ),
            requestedUrls = requestedUrls,
        )

        val error = assertFailsWith<DomainError.Unavailable> {
            source.fetchSince(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID))
        }

        assertEquals(2, requestedUrls.size)
        assertTrue(error.cause?.message.orEmpty().contains("410"))
    }

    @Test
    fun goneFollowedByProbeHttpErrorOrMalformedBodyReturnsTypedDomainError() = runTest {
        val failingProbes = listOf(
            HttpStatusCode.BadRequest to """{"error":"bad_request"}""",
            HttpStatusCode.InternalServerError to """{"error":"internal"}""",
            HttpStatusCode.ServiceUnavailable to """{"error":"unavailable"}""",
            HttpStatusCode.OK to """{"version":1,"source_id":"s","next_after":1}""",
            HttpStatusCode.OK to "{not json",
        )
        for ((probeStatus, probeBody) in failingProbes) {
            val requestedUrls = mutableListOf<String>()
            val source = sourceWithResponses(
                responsesByAfter = mapOf(
                    1054L to (HttpStatusCode.Gone to """{"error":"gone"}"""),
                    0L to (probeStatus to probeBody),
                ),
                requestedUrls = requestedUrls,
            )

            val error = assertFailsWith<DomainError.Unavailable> {
                source.fetchSince(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID))
            }

            assertEquals(2, requestedUrls.size)
            assertTrue(error.message.orEmpty().isNotBlank())
        }
    }

    @Test
    fun goneFollowedByProbeNetworkFailureReturnsTypedNetworkError() = runTest {
        val failure = IOException("connection refused")
        val requestedUrls = mutableListOf<String>()
        val engine = MockEngine { request ->
            requestedUrls += request.url.toString()
            if (request.url.parameters["after"] == "0") {
                throw failure
            }
            respond(
                content = """{"error":"gone"}""",
                status = HttpStatusCode.Gone,
                headers = jsonHeaders(),
            )
        }
        val source = LocalEventsSource(HttpClient(engine), RecordingOffsetResolver())

        val error = assertFailsWith<DomainError.Network> {
            source.fetchSince(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID))
        }

        assertIs<IOException>(error.cause)
        assertEquals(2, requestedUrls.size)
    }

    @Test
    fun rethrowsCancellationDuringTheGoneProbe() = runTest {
        val cancellation = CancellationException("cancelled")
        val engine = MockEngine { request ->
            if (request.url.parameters["after"] == "0") {
                throw cancellation
            }
            respond(
                content = """{"error":"gone"}""",
                status = HttpStatusCode.Gone,
                headers = jsonHeaders(),
            )
        }
        val source = LocalEventsSource(HttpClient(engine), RecordingOffsetResolver())

        val thrown = assertFailsWith<CancellationException> {
            source.fetchSince(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID))
        }

        assertEquals(cancellation.message, thrown.message)
    }
}
