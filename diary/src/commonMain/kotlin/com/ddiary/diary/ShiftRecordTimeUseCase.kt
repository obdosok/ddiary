package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime

/**
 * Shifts an event time by whole minutes while keeping its recorded UTC offset, and refuses a
 * result later than [Clock] now (docs/specs/0004-diary.md; UI spec 0004).
 */
class ShiftRecordTimeUseCase(private val clock: Clock) {
    fun shift(eventTime: EventTime, minutes: Int): EventTime {
        val shifted = eventTime.copy(utcEpochMs = eventTime.utcEpochMs + minutes * MINUTE_MS)
        if (shifted.utcEpochMs > clock.nowUtcEpochMs()) {
            throw DomainError.Validation(DomainError.Field.EVENT_TIME)
        }
        return shifted
    }

    private companion object {
        const val MINUTE_MS = 60_000L
    }
}
