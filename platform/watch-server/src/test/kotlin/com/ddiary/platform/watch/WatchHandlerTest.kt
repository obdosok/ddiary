package com.ddiary.platform.watch

import java.io.ByteArrayInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class WatchHandlerTest {
    private val readings = FakeReadings(listOf(reading(120.0, NOW - 1000)))
    private val handler = WatchInfoHandler(readings, FixedClock(), { 77 }, { WatchExtension.EMPTY })

    private fun parse(raw: String) = readRequest(ByteArrayInputStream(raw.toByteArray()))

    private suspend fun get(target: String, method: String = "GET") =
        handler.handle(assertIs<WatchRequest.Parsed>(parse("$method $target HTTP/1.1\r\nHost: x\r\n\r\n")))

    @Test
    fun infoJsonIsServed() = runTest {
        val response = get("/info.json")
        assertEquals(STATUS_OK, response.status)
        assertEquals(true, response.body.startsWith("{\"status\":{\"now\":$NOW,\"isMgdl\":true,\"bat\":77}"))
        assertEquals(false, "\"graph\"" in response.body)
    }

    @Test
    fun graphIsOnlyServedOnRequest() = runTest {
        assertEquals(true, "\"graph\":{" in get("/info.json?graph=1").body)
    }

    @Test
    fun noDataIsAnEmptyObject() = runTest {
        readings.all.value = emptyList()
        assertEquals("{}", get("/info.json?graph=1").body)
    }

    @Test
    fun unknownRoutesAreNotFound() = runTest {
        for (path in listOf("/", "/sgv.json", "/info.json/", "/add_treatments", "/INFO.json")) {
            assertEquals(STATUS_NOT_FOUND, get(path).status, path)
        }
    }

    @Test
    fun otherMethodsAreNotAllowed() = runTest {
        for (method in listOf("POST", "PUT", "DELETE", "HEAD", "OPTIONS")) {
            val response = get("/info.json", method)
            assertEquals(STATUS_METHOD_NOT_ALLOWED, response.status, method)
            assertEquals("GET", response.allow)
        }
    }

    @Test
    fun oversizedRequestLineIsRejected() {
        val rejected = parse("GET /info.json?${"a".repeat(MAX_LINE_BYTES)} HTTP/1.1\r\n\r\n")
        assertEquals(WatchRequest.Rejected(STATUS_HEADERS_TOO_LARGE), rejected)
    }

    @Test
    fun tooManyOrTooLongHeadersAreRejected() {
        val many = "GET /info.json HTTP/1.1\r\n" + "X: 1\r\n".repeat(MAX_HEADER_LINES + 1) + "\r\n"
        assertEquals(WatchRequest.Rejected(STATUS_HEADERS_TOO_LARGE), parse(many))
        val atLimit = "GET /info.json HTTP/1.1\r\n" + "X: 1\r\n".repeat(MAX_HEADER_LINES) + "\r\n"
        assertIs<WatchRequest.Parsed>(parse(atLimit))
        assertEquals(
            WatchRequest.Rejected(STATUS_HEADERS_TOO_LARGE),
            parse("GET /info.json HTTP/1.1\r\nX: ${"a".repeat(MAX_LINE_BYTES)}\r\n\r\n"),
        )
    }

    @Test
    fun malformedRequestsAreBadRequests() {
        assertEquals(WatchRequest.Rejected(STATUS_BAD_REQUEST), parse("nonsense\r\n\r\n"))
        assertEquals(WatchRequest.Rejected(STATUS_BAD_REQUEST), parse("GET /info.json HTTP/1.1\r\nX: 1\r\n"))
        assertEquals(WatchRequest.Empty, parse(""))
    }

    @Test
    fun longPollReturnsEarlyOnANewReading() = runTest {
        val newest = NOW - 1000
        var done = false
        val job = launch {
            awaitNewerReading(readings.latest(), newest, 60)
            done = true
        }
        advanceTimeBy(10_000)
        assertEquals(false, done)
        readings.all.value = readings.all.value + reading(130.0, NOW)
        job.join()
        assertEquals(true, done)
        assertEquals(10_000L, currentTime)
    }

    @Test
    fun longPollReturnsAtTheDeadlineWithoutANewReading() = runTest {
        awaitNewerReading(readings.latest(), NOW - 1000, 5)
        assertEquals(5_000L, currentTime)
    }

    @Test
    fun longPollReturnsAtOnceWhenAReadingIsAlreadyNewer() = runTest {
        awaitNewerReading(readings.latest(), NOW - 5000, 60)
        assertEquals(0L, currentTime)
    }

    @Test
    fun waitIsClampedToTheAllowedRange() = runTest {
        val wait = launch { get("/info.json?newer_than=${NOW}&wait=100000") }
        advanceTimeBy(MAX_WAIT_SECONDS * 1000 - 1)
        assertEquals(true, wait.isActive)
        advanceTimeBy(2)
        assertEquals(true, wait.isCompleted)
    }
}
