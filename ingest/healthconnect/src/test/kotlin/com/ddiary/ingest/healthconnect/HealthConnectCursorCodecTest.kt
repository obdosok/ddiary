package com.ddiary.ingest.healthconnect

import com.ddiary.domain.DomainError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HealthConnectCursorCodecTest {
    @Test
    fun `backfill cursor round trips`() {
        val cursor = HealthConnectActivityCursor.Backfill(T0, T0 + DAY)
        assertEquals(cursor, HealthConnectCursorCodec.decode(HealthConnectCursorCodec.encode(cursor)))
    }

    @Test
    fun `tracking cursor round trips tokens with separators and symbols`() {
        val cursor = HealthConnectActivityCursor.Tracking("a.b/c+d==", "tok 2", "ток3")
        assertEquals(cursor, HealthConnectCursorCodec.decode(HealthConnectCursorCodec.encode(cursor)))
    }

    @Test
    fun `sleep cursors round trip`() {
        listOf(
            HealthConnectSleepCursor.Backfill(T0, T0 + DAY),
            HealthConnectSleepCursor.Tracking("a.b/c+d=="),
        ).forEach { assertEquals(it, HealthConnectSleepCursorCodec.decode(HealthConnectSleepCursorCodec.encode(it))) }
    }

    @Test
    fun `corrupt sleep values are storage errors`() {
        listOf("", "x", "b.1", "b.a.b", "t", "t.!!!", "t.", "t.YQ.YQ").forEach {
            assertFailsWith<DomainError.Storage>(it) { HealthConnectSleepCursorCodec.decode(it) }
        }
    }

    @Test
    fun `corrupt values are storage errors`() {
        listOf("", "x", "b.1", "b.a.b", "t.a.b", "t.!!!.YQ.YQ", "t..YQ.YQ", "b.1.2.3").forEach {
            assertFailsWith<DomainError.Storage>(it) { HealthConnectCursorCodec.decode(it) }
        }
    }
}
