package com.ddiary.diary

import com.ddiary.domain.EventTime

/** One of the latest Home records across manual glucose, insulin, and active meals (docs/specs/0004-diary.md). */
sealed interface HomeRecord {
    val id: String
    val eventTime: EventTime

    data class Glucose(val reading: GlucoseReading) : HomeRecord {
        override val id: String get() = reading.id
        override val eventTime: EventTime get() = reading.eventTime
    }

    data class Insulin(val record: InsulinRecord) : HomeRecord {
        override val id: String get() = record.id
        override val eventTime: EventTime get() = record.eventTime
    }

    data class Meal(val meal: MealReading) : HomeRecord {
        override val id: String get() = meal.id
        override val eventTime: EventTime get() = meal.eventTime
    }
}
