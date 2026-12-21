package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.activity.ActivitySession

/**
 * One record in History across manual glucose, insulin, active meals, and activity sessions
 * (docs/specs/ui/0004-history-and-edit.md).
 */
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

    data class Meal(val meal: MealReading) : HistoryRecord {
        override val id: String get() = meal.id
        override val eventTime: EventTime get() = meal.eventTime
    }

    /** An active activity session, placed by its start (docs/specs/ui/0018-activity-band-and-manual-activity.md). */
    data class Activity(val session: ActivitySession) : HistoryRecord {
        override val id: String get() = session.id
        override val eventTime: EventTime get() = session.start
    }
}
