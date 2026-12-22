package com.ddiary.ingest.healthconnect

import com.ddiary.domain.DomainError

/** String form of [HealthConnectSleepCursor]; same rules as [HealthConnectCursorCodec]. */
object HealthConnectSleepCursorCodec {
    private const val BACKFILL_PARTS = 3
    private const val TRACKING_PARTS = 2
    private val separator = HealthConnectCursorCodec.SEPARATOR.toString()

    fun encode(cursor: HealthConnectSleepCursor): String = when (cursor) {
        is HealthConnectSleepCursor.Backfill ->
            listOf(HealthConnectCursorCodec.BACKFILL, cursor.nextDayStartMs, cursor.untilMs).joinToString(separator)
        is HealthConnectSleepCursor.Tracking ->
            listOf(HealthConnectCursorCodec.TRACKING, HealthConnectCursorCodec.encodeToken(cursor.sleepToken))
                .joinToString(separator)
    }

    /** Throws [DomainError.Storage] for a value this codec did not write. */
    fun decode(value: String): HealthConnectSleepCursor {
        val parts = value.split(HealthConnectCursorCodec.SEPARATOR)
        return when {
            parts[0] == HealthConnectCursorCodec.BACKFILL && parts.size == BACKFILL_PARTS -> {
                val next = parts[1].toLongOrNull() ?: HealthConnectCursorCodec.corrupt()
                val until = parts[2].toLongOrNull() ?: HealthConnectCursorCodec.corrupt()
                HealthConnectSleepCursor.Backfill(next, until)
            }
            parts[0] == HealthConnectCursorCodec.TRACKING && parts.size == TRACKING_PARTS ->
                HealthConnectSleepCursor.Tracking(HealthConnectCursorCodec.decodeToken(parts[1]))
            else -> HealthConnectCursorCodec.corrupt()
        }
    }
}
