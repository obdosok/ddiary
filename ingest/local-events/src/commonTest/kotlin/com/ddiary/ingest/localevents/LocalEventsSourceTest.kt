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

    private fun eventJson(
        id: String,
        type: String,
        payload: String = "",
        revision: Long = 1,
        times: Pair<String, String>? = null,
    ): String {
        val (occurredAt, receivedAt) = times ?: DEFAULT_TIMES
        val payloadPart = if (payload.isEmpty()) "" else ",$payload"
        return """{"seq":1,"id":"$id","revision":$revision,"type":"$type",""" +
            """"occurred_at":"$occurredAt","received_at":"$receivedAt","deleted":false$payloadPart}"""
    }

    private fun glucoseEvent(id: String, occurredAt: String, receivedAt: String): String =
        eventJson(
            id = id,
            type = "glucose",
            payload = GLUCOSE_PAYLOAD,
            times = occurredAt to receivedAt,
        )

    private suspend fun assertEventSkipped(badEvent: String) {
        val good = glucoseEvent("g:ok", "2026-07-26T18:17:00.000Z", "2026-07-29T13:05:33.352Z")
        val source = sourceReturning(pageJson(nextAfter = 42, hasMore = true, events = listOf(good, badEvent)))

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch

        assertEquals(LocalEventsCursor(after = 42, pinnedSourceId = TEST_SOURCE_ID), page.nextCursor)
        assertTrue(page.hasMore)
        assertEquals(1, page.skipped)
        assertEquals(listOf("g:ok"), page.events.map { it.externalId })
    }

    @Test
    fun requestsThePageAfterTheCursorAndReturnsTheNextCursorAndHasMore() = runTest {
        val requestedUrls = mutableListOf<String>()
        val glucose = glucoseEvent("glucose:1", "2026-07-26T18:17:00.000Z", "2026-07-29T13:05:33.352Z")
        val source = sourceReturning(
            pageJson(nextAfter = 1052, hasMore = true, events = listOf(glucose)),
            requestedUrls = requestedUrls,
        )

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch

        assertEquals(listOf("http://127.0.0.1:29863/api/v1/events?after=0&limit=500"), requestedUrls)
        assertEquals(LocalEventsCursor(after = 1052, pinnedSourceId = TEST_SOURCE_ID), page.nextCursor)
        assertTrue(page.hasMore)
        assertEquals(0, page.skipped)
        assertEquals(1, page.events.size)
        assertEquals("glucose:1", page.events.single().externalId)
    }

    @Test
    fun passesTheCursorAsAfterAndReturnsAnEmptyLastPageUnchanged() = runTest {
        val requestedUrls = mutableListOf<String>()
        val source = sourceReturning(pageJson(nextAfter = 1054, hasMore = false), requestedUrls = requestedUrls)

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(
            source.fetchSince(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID)),
        ).batch

        assertEquals(listOf("http://127.0.0.1:29863/api/v1/events?after=1054&limit=500"), requestedUrls)
        assertEquals(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID), page.nextCursor)
        assertFalse(page.hasMore)
        assertTrue(page.events.isEmpty())
        assertEquals(0, page.skipped)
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
                            """"occurred_at":"2026-07-26T18:17:00.000Z",""" +
                            """"received_at":"2026-07-29T13:05:33.352Z","deleted":false,""" +
                            """"value":7.232911080860354,"unit":"mmol/L","source":"libre_ble"}""",
                    ),
                ),
                status = HttpStatusCode.OK,
                headers = jsonHeaders(),
            )
        }
        val source = LocalEventsSource(HttpClient(engine), resolver)

        val event = assertIs<GlucoseSourceEvent.Active>(
            assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch.events.single(),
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
            eventJson("g:1", "glucose", "\"value\":112.5,\"unit\":\"mg/dL\",\"source\":\"xdrip_sgv\""),
            eventJson(
                "g:2",
                "glucose",
                "\"value\":-1.5,\"unit\":\"mmol/L\",\"source\":\"libre_ble\"",
                times = "2026-07-26T18:17:00.000Z" to "2026-07-26T18:18:00.000Z",
            ),
            eventJson(
                "g:3",
                "glucose",
                "\"value\":150.0,\"unit\":\"mmol/L\",\"source\":\"xdrip_broadcast\"",
                times = "2026-07-26T18:17:00.000Z" to "2026-07-26T18:18:00.000Z",
            ),
        )
        val source = sourceReturning(pageJson(nextAfter = 3, events = events))

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch

        val mapped = page.events.map { assertIs<GlucoseSourceEvent.Active>(it) }
        assertEquals(listOf(112.5, -27.0273, 2702.73), mapped.map { it.mgDl })
        assertEquals(listOf("xdrip_sgv", "libre_ble", "xdrip_broadcast"), mapped.map { it.sourceChannel })
        assertEquals(0, page.skipped)
    }

    @Test
    fun skipsGlucoseEventWithUnknownUnitAndKeepsPageAndCursor() = runTest {
        assertEventSkipped(
            eventJson("g:bad-unit", "glucose", "\"value\":7.0,\"unit\":\"g/L\",\"source\":\"libre_ble\""),
        )
    }

    @Test
    fun skipsGlucoseEventWhoseMmolConversionIsNonFiniteAndKeepsPageAndCursor() = runTest {
        assertEventSkipped(
            eventJson("g:overflow", "glucose", "\"value\":1e308,\"unit\":\"mmol/L\",\"source\":\"libre_ble\""),
        )
    }

    @Test
    fun skipsInsulinEventWithInvalidUnitsAndKeepsPageAndCursor() = runTest {
        assertEventSkipped(
            eventJson("i:bad-units", "insulin", "\"units\":-1,\"kind\":\"bolus\",\"product\":\"Rapid-Acting X\""),
        )
    }

    @Test
    fun skipsEventsWithMissingOrInvalidPerTypeFieldsAndKeepsPageAndCursor() = runTest {
        val badEvents = listOf(
            eventJson("g:missing-value", "glucose", "\"unit\":\"mmol/L\",\"source\":\"libre_ble\""),
            eventJson("g:bad-unit-type", "glucose", "\"value\":7.0,\"unit\":1,\"source\":\"libre_ble\""),
            eventJson("i:missing-product", "insulin", "\"units\":2,\"kind\":\"bolus\""),
            eventJson("m:missing-text", "meal", "\"carbs_g\":10"),
            """{"seq":1,"id":123,"revision":1,"type":"glucose","occurred_at":"2026-07-26T18:17:00.000Z",""" +
                """"received_at":"2026-07-29T13:05:33.352Z","deleted":false,"value":7.0,"unit":"mmol/L"}""",
        )
        for (badEvent in badEvents) {
            assertEventSkipped(badEvent)
        }
    }

    @Test
    fun skipsEventWithRevisionBelowOneAndKeepsPageAndCursor() = runTest {
        assertEventSkipped(eventJson("g:rev0", "glucose", GLUCOSE_PAYLOAD, revision = 0))
        assertEventSkipped(eventJson("g:revneg", "glucose", GLUCOSE_PAYLOAD, revision = -1))
    }

    @Test
    fun skipsEventWithBadOccurredAtOrReceivedAtAndKeepsPageAndCursor() = runTest {
        assertEventSkipped(
            eventJson(
                "g:bad-occurred",
                "glucose",
                GLUCOSE_PAYLOAD,
                times = "2026-02-30T18:17:00.000Z" to "2026-07-29T13:05:33.352Z",
            ),
        )
        assertEventSkipped(
            eventJson(
                "g:bad-received",
                "glucose",
                GLUCOSE_PAYLOAD,
                times = "2026-07-26T18:17:00.000Z" to "not-a-time",
            ),
        )
    }

    @Test
    fun skipsOccurredAtMoreThan60SecondsAheadOfReceivedAtAndKeepsPageAndCursor() = runTest {
        assertEventSkipped(
            eventJson(
                "g:too-far-ahead",
                "glucose",
                GLUCOSE_PAYLOAD,
                times = "2026-07-26T18:17:00.001Z" to "2026-07-26T18:16:00.000Z",
            ),
        )
    }

    @Test
    fun skipsNonObjectEventElementsAndKeepsPageAndCursor() = runTest {
        assertEventSkipped("\"not-an-event\"")
    }

    @Test
    fun acceptsOccurredAtUpTo60SecondsAheadOfReceivedAt() = runTest {
        val atLimit = glucoseEvent(
            id = "g:60",
            occurredAt = "2026-07-26T18:17:00.000Z",
            receivedAt = "2026-07-26T18:16:00.000Z",
        )
        val source = sourceReturning(pageJson(nextAfter = 1, events = listOf(atLimit)))

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch

        assertEquals("g:60", page.events.single().externalId)
        assertEquals(0, page.skipped)
    }

    @Test
    fun returnsTypedDomainErrorsForHttpErrorStatusesWithoutACursor() = runTest {
        val failingStatuses = listOf(
            HttpStatusCode.BadRequest,
            HttpStatusCode.InternalServerError,
            HttpStatusCode.ServiceUnavailable,
        )
        for (status in failingStatuses) {
            val responseBody = """{"error":"bad_request","message":"glucose 7.232911080860354"}"""
            val source = sourceReturning(responseBody, status = status)

            val error = assertFailsWith<DomainError.Unavailable> {
                source.fetchSince(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID))
            }

            assertFalse(error.message.orEmpty().contains("7.232911080860354"))
            assertFalse(error.toString().contains("7.232911080860354"))
        }
    }

    @Test
    fun mapsUnreachableHostToNetworkDomainError() = runTest {
        val failure = IOException("connection refused")
        val engine = MockEngine { throw failure }
        val source = LocalEventsSource(HttpClient(engine), RecordingOffsetResolver())

        val error = assertFailsWith<DomainError.Network> {
            source.fetchSince(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID))
        }

        assertIs<IOException>(error.cause)
    }

    @Test
    fun rethrowsCancellationInsteadOfWrappingIt() = runTest {
        val cancellation = CancellationException("cancelled")
        val engine = MockEngine { throw cancellation }
        val source = LocalEventsSource(HttpClient(engine), RecordingOffsetResolver())

        val thrown = assertFailsWith<CancellationException> {
            source.fetchSince(LocalEventsCursor(after = 1054, pinnedSourceId = TEST_SOURCE_ID))
        }

        assertEquals(cancellation.message, thrown.message)
    }

    @Test
    fun mapsMalformedJsonAndInvalidEnvelopeToTypedDomainErrorWithoutLeakingHealthValue() = runTest {
        val leakedValue = "7.232911080860354"
        val validEvent = """{"seq":1,"id":"g:1","revision":1,"type":"glucose",""" +
            """"occurred_at":"2026-07-26T18:17:00.000Z","received_at":"2026-07-29T13:05:33.352Z",""" +
            """"deleted":false,"value":$leakedValue,"unit":"mmol/L","source":"libre_ble"}"""
        val malformedBodies = listOf(
            """{"version":1,"source_id":"s","next_after":1,"has_more":false,"events":[$validEvent""",
            """{"version":1,"source_id":"s","has_more":false,"events":[$validEvent]}""",
            """{"version":2,"source_id":"s","next_after":1,"has_more":false,"events":[$validEvent]}""",
            """{"version":1,"next_after":1,"has_more":false,"events":[$validEvent]}""",
            """{"version":1,"source_id":"s","next_after":1,"events":[$validEvent]}""",
            """{"version":1,"source_id":"s","next_after":1,"has_more":false}""",
            """{"version":1,"source_id":"s","next_after":1,"has_more":false,"events":{}}""",
            "{not json $leakedValue",
        )
        for (body in malformedBodies) {
            val source = sourceReturning(body)

            val error = assertFailsWith<DomainError> { source.fetchSince(null) }

            assertIs<DomainError.Unavailable>(error)
            assertFalse(error.message.orEmpty().contains(leakedValue))
            assertFalse(error.toString().contains(leakedValue))
        }
    }

    @Test
    fun parsesSpecUtcTimestampsInMillisecondZFormat() = runTest {
        val event = glucoseEvent(
            id = "g:spec",
            occurredAt = "2026-07-26T18:17:00.000Z",
            receivedAt = "2026-07-29T13:05:33.352Z",
        )
        val source = sourceReturning(pageJson(nextAfter = 1, events = listOf(event)))

        val mapped = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch.events.single()

        assertEquals(1_785_089_820_000L, mapped.eventTime.utcEpochMs)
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

        val events = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch.events

        assertEquals(listOf(1_709_208_000_000L, 1_798_761_599_999L), events.map { it.eventTime.utcEpochMs })
    }

    private companion object {
        const val GLUCOSE_PAYLOAD = "\"value\":7.0,\"unit\":\"mmol/L\",\"source\":\"libre_ble\""
        val DEFAULT_TIMES = "2026-07-26T18:17:00.000Z" to "2026-07-29T13:05:33.352Z"
    }
}
