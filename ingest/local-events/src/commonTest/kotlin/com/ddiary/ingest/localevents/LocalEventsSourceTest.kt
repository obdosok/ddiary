package com.ddiary.ingest.localevents

import com.ddiary.domain.DomainError
import com.ddiary.domain.PullResult
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucoseSourceEvent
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
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LocalEventsSourceTest {

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun sourceReturning(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        requestedUrls: MutableList<String> = mutableListOf(),
    ): LocalEventsSource {
        val engine = MockEngine { request ->
            requestedUrls += request.url.toString()
            respond(content = body, status = status, headers = jsonHeaders())
        }
        return LocalEventsSource(HttpClient(engine), RecordingOffsetResolver())
    }

    @Test
    fun requestsThePageAfterTheCursorAndReturnsTheNextCursorAndHasMore() = runTest {
        val requestedUrls = mutableListOf<String>()
        val glucose = """{"seq":1052,"id":"glucose:1","revision":1,"type":"glucose",""" +
            """"occurred_at":"2026-07-26T18:17:00.000Z","received_at":"2026-07-29T13:05:33.352Z",""" +
            """"deleted":false,"value":7.0,"unit":"mmol/L","source":"libre_ble"}"""
        val source = sourceReturning(
            pageJson(nextAfter = 1052, hasMore = true, events = listOf(glucose)),
            requestedUrls = requestedUrls,
        )

        val page = assertIs<PullResult.Page<Long>>(source.fetchSince(null)).batch

        assertEquals(listOf("http://127.0.0.1:29863/api/v1/events?after=0&limit=500"), requestedUrls)
        assertEquals(1052L, page.nextCursor)
        assertTrue(page.hasMore)
        assertEquals(1, page.events.size)
        assertEquals("glucose:1", page.events.single().externalId)
    }

    @Test
    fun passesTheCursorAsAfterAndReturnsAnEmptyLastPageUnchanged() = runTest {
        val requestedUrls = mutableListOf<String>()
        val source = sourceReturning(pageJson(nextAfter = 1054, hasMore = false), requestedUrls = requestedUrls)

        val page = assertIs<PullResult.Page<Long>>(source.fetchSince(1054L)).batch

        assertEquals(listOf("http://127.0.0.1:29863/api/v1/events?after=1054&limit=500"), requestedUrls)
        assertEquals(1054L, page.nextCursor)
        assertFalse(page.hasMore)
        assertTrue(page.events.isEmpty())
    }

    @Test
    fun mapsMmolLGlucoseWithoutRoundingAndKeepsChannelAndProvenance() = runTest {
        val resolver = RecordingOffsetResolver(offsetSeconds = 7200)
        val engine = MockEngine {
            respond(
                content = pageJson(
                    nextAfter = 1052,
                    events = listOf(
                        """{"seq":1052,"id":"glucose:1785089820000","revision":1,"type":"glucose",""" +
                            """"occurred_at":"2026-07-26T18:17:00.000Z","received_at":"2026-07-29T13:05:33.352Z",""" +
                            """"deleted":false,"value":7.232911080860354,"unit":"mmol/L","source":"libre_ble"}""",
                    ),
                ),
                status = HttpStatusCode.OK,
                headers = jsonHeaders(),
            )
        }
        val source = LocalEventsSource(HttpClient(engine), resolver)

        val event = assertIs<GlucoseSourceEvent.Active>(
            assertIs<PullResult.Page<Long>>(source.fetchSince(0L)).batch.events.single(),
        )

        assertEquals(130.32403843715804, event.mgDl)
        assertEquals("libre_ble", event.sourceChannel)
        assertEquals(SourceId.LOCAL_COMPANION, event.source)
        assertEquals("glucose:1785089820000", event.externalId)
        assertEquals(1L, event.sourceRevision)
        assertFalse(event.isDeleted)
        assertEquals(1_785_089_820_000L, event.eventTime.utcEpochMs)
        assertEquals(7200, event.eventTime.utcOffsetSeconds)
        assertEquals(listOf(1_785_089_820_000L), resolver.requestedInstants)
    }

    @Test
    fun mapsMgDlDirectlyAndPassesNegativeAndHugeValuesThrough() = runTest {
        val events = listOf(
            """{"seq":1,"id":"g:1","revision":1,"type":"glucose",""" +
                """"occurred_at":"2026-07-24T22:34:00.000Z","received_at":"2026-07-24T22:34:01.000Z",""" +
                """"deleted":false,"value":112.5,"unit":"mg/dL","source":"xdrip_sgv"}""",
            """{"seq":2,"id":"g:2","revision":1,"type":"glucose",""" +
                """"occurred_at":"2026-07-24T22:34:00.000Z","received_at":"2026-07-24T22:34:01.000Z",""" +
                """"deleted":false,"value":-1.5,"unit":"mmol/L","source":"libre_ble"}""",
            """{"seq":3,"id":"g:3","revision":1,"type":"glucose",""" +
                """"occurred_at":"2026-07-24T22:34:00.000Z","received_at":"2026-07-24T22:34:01.000Z",""" +
                """"deleted":false,"value":150.0,"unit":"mmol/L","source":"xdrip_broadcast"}""",
        )
        val source = sourceReturning(pageJson(nextAfter = 3, events = events))

        val page = assertIs<PullResult.Page<Long>>(source.fetchSince(null)).batch

        val mapped = page.events.map { assertIs<GlucoseSourceEvent.Active>(it) }
        assertEquals(listOf(112.5, -27.0273, 2702.73), mapped.map { it.mgDl })
        assertEquals(listOf("xdrip_sgv", "libre_ble", "xdrip_broadcast"), mapped.map { it.sourceChannel })
    }

    @Test
    fun failsThePageOnAnUnknownGlucoseUnit() = runTest {
        val event = """{"seq":1,"id":"g:1","revision":1,"type":"glucose",""" +
            """"occurred_at":"2026-07-24T22:34:00.000Z","received_at":"2026-07-24T22:34:01.000Z",""" +
            """"deleted":false,"value":7.0,"unit":"g/L","source":"libre_ble"}"""
        val source = sourceReturning(pageJson(nextAfter = 1, events = listOf(event)))

        assertFailsWith<DomainError.Unavailable> { source.fetchSince(null) }
    }

    @Test
    fun returnsTypedDomainErrorsForHttpErrorStatusesWithoutACursor() = runTest {
        val failingStatuses = listOf(
            HttpStatusCode.BadRequest,
            HttpStatusCode.InternalServerError,
            HttpStatusCode.ServiceUnavailable,
        )
        for (status in failingStatuses) {
            val responseBody = """{"error":"bad_request","message":"glucose 7.2"}"""
            val source = sourceReturning(responseBody, status = status)

            val error = assertFailsWith<DomainError.Unavailable> { source.fetchSince(1054L) }

            assertFalse(error.message.orEmpty().contains("glucose"))
            assertFalse(error.toString().contains("glucose"))
        }
    }

    @Test
    fun mapsUnreachableHostToNetworkDomainError() = runTest {
        val failure = IOException("connection refused")
        val engine = MockEngine { throw failure }
        val source = LocalEventsSource(HttpClient(engine), RecordingOffsetResolver())

        val error = assertFailsWith<DomainError.Network> { source.fetchSince(1054L) }

        assertIs<IOException>(error.cause)
    }

    @Test
    fun rethrowsCancellationInsteadOfWrappingIt() = runTest {
        val cancellation = CancellationException("cancelled")
        val engine = MockEngine { throw cancellation }
        val source = LocalEventsSource(HttpClient(engine), RecordingOffsetResolver())

        val thrown = assertFailsWith<CancellationException> { source.fetchSince(1054L) }

        assertEquals(cancellation.message, thrown.message)
    }

    @Test
    fun mapsMalformedJsonAndMissingResponseFieldsToTypedDomainError() = runTest {
        val malformed = listOf(
            "{not json",
            """{"version":1,"next_after":1,"has_more":false,"events":[]}""",
            """{"version":1,"source_id":"s","has_more":false,"events":[]}""",
            """{"version":1,"source_id":"s","next_after":1,"has_more":false}""",
            """{"version":1,"source_id":"s","next_after":1,"has_more":false,"events":[{"type":"glucose"}]}""",
        )
        for (body in malformed) {
            val source = sourceReturning(body)

            val error = assertFailsWith<DomainError> { source.fetchSince(null) }

            assertIs<DomainError.Unavailable>(error)
            assertFalse(error.message.orEmpty().contains("glucose"))
            assertFalse(error.toString().contains("7.2"))
        }
    }

    @Test
    fun acceptsOccurredAtUpTo60SecondsAheadOfReceivedAt() = runTest {
        val atLimit = glucoseEvent(
            id = "g:60",
            occurredAt = "2026-07-26T18:17:00.000Z",
            receivedAt = "2026-07-26T18:16:00.000Z",
        )
        val source = sourceReturning(pageJson(nextAfter = 1, events = listOf(atLimit)))

        val page = assertIs<PullResult.Page<Long>>(source.fetchSince(null)).batch

        assertEquals("g:60", page.events.single().externalId)
    }

    @Test
    fun rejectsOccurredAtMoreThan60SecondsAheadOfReceivedAt() = runTest {
        val beyondLimit = glucoseEvent(
            id = "g:60.001",
            occurredAt = "2026-07-26T18:17:00.001Z",
            receivedAt = "2026-07-26T18:16:00.000Z",
        )
        val source = sourceReturning(pageJson(nextAfter = 1, events = listOf(beyondLimit)))

        val error = assertFailsWith<DomainError.Validation> { source.fetchSince(null) }

        assertEquals(DomainError.Field.EVENT_TIME, error.field)
    }

    @Test
    fun rejectsInvalidTimestampAsValidationError() = runTest {
        val invalid = glucoseEvent(
            id = "g:bad",
            occurredAt = "2026-02-30T18:17:00.000Z",
            receivedAt = "2026-07-29T13:05:33.352Z",
        )
        val source = sourceReturning(pageJson(nextAfter = 1, events = listOf(invalid)))

        val error = assertFailsWith<DomainError.Validation> { source.fetchSince(null) }

        assertEquals(DomainError.Field.EVENT_TIME, error.field)
    }

    @Test
    fun parsesUtcTimestampsAcrossMonthAndLeapYearBoundaries() = runTest {
        val leapDay = glucoseEvent(
            id = "g:leap",
            occurredAt = "2024-02-29T12:00:00.000Z",
            receivedAt = "2024-02-29T12:00:01.000Z",
        )
        val yearEnd = glucoseEvent(
            id = "g:year",
            occurredAt = "2026-12-31T23:59:59.999Z",
            receivedAt = "2027-01-01T00:00:00.000Z",
        )
        val source = sourceReturning(pageJson(nextAfter = 2, events = listOf(leapDay, yearEnd)))

        val events = assertIs<PullResult.Page<Long>>(source.fetchSince(null)).batch.events

        assertEquals(listOf(1_709_208_000_000L, 1_798_761_599_999L), events.map { it.eventTime.utcEpochMs })
    }

    private fun glucoseEvent(id: String, occurredAt: String, receivedAt: String): String =
        """{"seq":1,"id":"$id","revision":1,"type":"glucose","occurred_at":"$occurredAt",""" +
            """"received_at":"$receivedAt","deleted":false,"value":7.0,"unit":"mmol/L","source":"libre_ble"}"""
}
