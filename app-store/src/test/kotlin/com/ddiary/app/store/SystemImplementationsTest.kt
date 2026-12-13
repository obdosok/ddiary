package com.ddiary.app.store

import com.ddiary.common.TraceId
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SystemImplementationsTest {
    @Test
    fun uuidIdGeneratorProducesUniqueValidTraceIds() {
        val generator = UuidIdGenerator()
        val ids = List(TRACE_ID_COUNT) { generator.nextId() }

        assertEquals(TRACE_ID_COUNT, ids.toSet().size)
        ids.forEach { id -> TraceId(id) }
    }

    @Test
    fun systemClockTracksTheSystemTimeAndZone() {
        val clock = SystemClock()
        val before = System.currentTimeMillis()
        val now = clock.nowUtcEpochMs()
        val after = System.currentTimeMillis()

        assertTrue(now in before..after)
        val expectedOffset = ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(now)).totalSeconds
        assertEquals(expectedOffset, clock.currentUtcOffsetSeconds())
    }

    private companion object {
        const val TRACE_ID_COUNT = 100
    }
}
