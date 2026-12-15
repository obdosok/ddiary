package com.ddiary.diary

import com.ddiary.domain.EventTime

/** One record in History across manual glucose and insulin (docs/specs/ui/0004-history-and-edit.md). */
sealed interface HistoryRecord {
    val id: String
    val eventTime: EventTime

    data class Glucose(val reading: GlucoseReading) : HistoryRecord {
        override val id: String get() = reading.id
        override val eventTime: EventTime get() = reading.eventTime
    }

    data class Insulin(val record: InsulinRecord) : HistoryRecord {
        override val id: String get() = record.id
        override val eventTime: EventTime get() = record.eventTime
    }
}
