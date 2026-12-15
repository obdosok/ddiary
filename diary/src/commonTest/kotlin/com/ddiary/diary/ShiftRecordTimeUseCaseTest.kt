package com.ddiary.diary

import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class ShiftRecordTimeUseCaseTest {
    private val clock = FakeClock(epochMs = NOW)
    private val useCase = ShiftRecordTimeUseCase(clock)
    private val base = EventTime(utcEpochMs = NOW - 2 * HOUR_MS, utcOffsetSeconds = 7_200)

    @Test
    fun shiftsByTenAndThirtyMinutesInBothDirectionsKeepingTheUtcOffset() {
        for (minutes in listOf(-30, -10, 10, 30)) {
            val shifted = useCase.shift(base, minutes)

            assertEquals(base.utcEpochMs + minutes * MINUTE_MS, shifted.utcEpochMs)
            assertEquals(base.utcOffsetSeconds, shifted.utcOffsetSeconds)
        }
        val twice = useCase.shift(useCase.shift(base, -10), -10)
        assertEquals(base.utcEpochMs - 20 * MINUTE_MS, twice.utcEpochMs)
        assertEquals(base.utcOffsetSeconds, twice.utcOffsetSeconds)
    }

    @Test
    fun allowsReachingNowButRefusesAResultInTheFuture() {
        val nearNow = EventTime(utcEpochMs = NOW - 10 * MINUTE_MS, utcOffsetSeconds = 3_600)

        val atNow = useCase.shift(nearNow, 10)
        assertEquals(NOW, atNow.utcEpochMs)
        assertEquals(3_600, atNow.utcOffsetSeconds)

        val error = assertFailsWith<DomainError.Validation> { useCase.shift(nearNow, 30) }
        assertEquals(DomainError.Field.EVENT_TIME, error.field)
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val NOW = 1_800_000_000_000L
    }
}
