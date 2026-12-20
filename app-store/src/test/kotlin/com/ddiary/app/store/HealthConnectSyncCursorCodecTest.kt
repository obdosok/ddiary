package com.ddiary.app.store

import com.ddiary.diary.StoredSyncCursor
import com.ddiary.domain.DomainError
import com.ddiary.ingest.healthconnect.HealthConnectActivityCursor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class HealthConnectSyncCursorCodecTest {
    private val codec = HealthConnectSyncCursorCodec()

    @Test
    fun roundTripsABackfillCursorWithoutAPinnedSourceId() {
        val cursor = HealthConnectActivityCursor.Backfill(nextDayStartMs = 86_400_000L, untilMs = 172_800_000L)

        val stored = codec.encode(cursor)

        assertNull(stored.pinnedSourceId)
        assertEquals(cursor, codec.decode(stored.cursorValue, stored.pinnedSourceId))
    }

    @Test
    fun roundTripsATrackingCursorAndIgnoresAPinnedSourceId() {
        val cursor = HealthConnectActivityCursor.Tracking("hr-token", "steps-token", "session-token")

        val stored = codec.encode(cursor)

        assertEquals(cursor, codec.decode(stored.cursorValue, null))
        assertEquals(cursor, codec.decode(stored.cursorValue, "ignored"))
    }

    @Test
    fun encodesToTheModuleStringFormWithoutAPinnedSourceId() {
        val stored = codec.encode(HealthConnectActivityCursor.Backfill(1L, 2L))

        assertEquals(StoredSyncCursor(cursorValue = "b.1.2", pinnedSourceId = null), stored)
    }

    @Test
    fun rejectsACorruptCursorValueAsCorruptStorage() {
        listOf("", "garbage", "b.1", "b.x.2", "t.a.b", "t.!!.!!.!!").forEach { value ->
            assertFailsWith<DomainError.Storage>(value) { codec.decode(value, null) }
        }
    }
}
