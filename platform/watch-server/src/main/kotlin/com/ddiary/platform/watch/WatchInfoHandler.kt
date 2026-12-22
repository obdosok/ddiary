package com.ddiary.platform.watch

import com.ddiary.common.Clock
import com.ddiary.diary.GlucoseReading
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal const val INFO_PATH = "/info.json"
internal const val MIN_WAIT_SECONDS = 1L
internal const val MAX_WAIT_SECONDS = 110L

/** Routes one parsed request: only `GET /info.json` exists, everything else is refused. */
internal class WatchInfoHandler(
    private val readings: WatchReadings,
    private val clock: Clock,
    private val batteryPercent: () -> Int,
    private val extension: suspend () -> WatchExtension,
    private val treatment: suspend () -> WatchTreatment = { WatchTreatment.NONE },
) {
    suspend fun handle(request: WatchRequest.Parsed): WatchResponse = when {
        request.method != "GET" -> WatchResponse(STATUS_METHOD_NOT_ALLOWED, "Method Not Allowed", allow = "GET")
        request.path != INFO_PATH -> WatchResponse(STATUS_NOT_FOUND, "Not Found")
        else -> {
            val newerThan = request.query["newer_than"]?.toLongOrNull()
            val wait = request.query["wait"]?.toLongOrNull()
            if (newerThan != null && wait != null) {
                awaitNewerReading(readings.latest(), newerThan, wait.coerceIn(MIN_WAIT_SECONDS, MAX_WAIT_SECONDS))
            }
            WatchResponse(STATUS_OK, info(graph = request.query["graph"] == "1"))
        }
    }

    private suspend fun info(graph: Boolean): String {
        val now = clock.nowUtcEpochMs()
        val latest = readings.latest().first()
        val graphReadings = if (graph && latest != null) {
            readings.between(now - GRAPH_WINDOW_MS, now + 1).first()
        } else {
            null
        }
        val unit = readings.displayUnit().first()
        val input = WatchPayloadInput(now, unit, latest, graphReadings, batteryPercent(), extension(), treatment())
        return buildInfoJson(input)
    }
}

/** Returns as soon as [latest] holds a reading newer than [newerThanMs], or after [waitSeconds]. */
internal suspend fun awaitNewerReading(latest: Flow<GlucoseReading?>, newerThanMs: Long, waitSeconds: Long) {
    withTimeoutOrNull(waitSeconds * MS_PER_SECOND) {
        latest.first { it != null && it.eventTime.utcEpochMs > newerThanMs }
    }
}

private const val MS_PER_SECOND = 1000L
