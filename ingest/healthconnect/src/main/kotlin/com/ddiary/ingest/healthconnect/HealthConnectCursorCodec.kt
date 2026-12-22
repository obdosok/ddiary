package com.ddiary.ingest.healthconnect

import com.ddiary.domain.DomainError
import java.util.Base64

/**
 * String form of the cursor. `:diary` never sees the cursor type: the composition root adapts this
 * codec to its `SyncCursorCodec` (this module does not depend on `:diary`).
 */
object HealthConnectCursorCodec {
    internal const val BACKFILL = "b"
    internal const val TRACKING = "t"
    internal const val SEPARATOR = '.'
    private const val BACKFILL_PARTS = 3
    private const val TRACKING_PARTS = 4

    fun encode(cursor: HealthConnectActivityCursor): String = when (cursor) {
        is HealthConnectActivityCursor.Backfill ->
            listOf(BACKFILL, cursor.nextDayStartMs, cursor.untilMs).joinToString(SEPARATOR.toString())
        is HealthConnectActivityCursor.Tracking -> listOf(
            TRACKING,
            encodeToken(cursor.heartRateToken),
            encodeToken(cursor.stepsToken),
            encodeToken(cursor.sessionToken),
        ).joinToString(SEPARATOR.toString())
    }

    /** Throws [DomainError.Storage] for a value this codec did not write. */
    fun decode(value: String): HealthConnectActivityCursor {
        val parts = value.split(SEPARATOR)
        return when {
            parts[0] == BACKFILL && parts.size == BACKFILL_PARTS -> {
                val next = parts[1].toLongOrNull() ?: corrupt()
                val until = parts[2].toLongOrNull() ?: corrupt()
                HealthConnectActivityCursor.Backfill(next, until)
            }
            parts[0] == TRACKING && parts.size == TRACKING_PARTS -> {
                val (heartRate, steps, sessions) = parts.drop(1).map(::decodeToken)
                HealthConnectActivityCursor.Tracking(heartRate, steps, sessions)
            }
            else -> corrupt()
        }
    }

    internal fun encodeToken(token: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(token.toByteArray(Charsets.UTF_8))

    internal fun decodeToken(encoded: String): String {
        val token = try {
            String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            corrupt()
        }
        return token.ifEmpty { corrupt() }
    }

    internal fun corrupt(): Nothing = throw DomainError.Storage(IllegalStateException("corrupt sync cursor"))
}
