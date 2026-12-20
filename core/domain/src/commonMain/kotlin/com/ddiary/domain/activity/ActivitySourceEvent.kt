package com.ddiary.domain.activity

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId

/**
 * Source-neutral activity event. Events carry raw source values, so the import can skip and count
 * the invalid ones instead of failing the batch (docs/specs/0004-diary.md section 12).
 */
sealed interface ActivitySourceEvent : SourceEvent {
    /** A minute sample; [externalId] is derived so the router's per-event contract holds. */
    data class Sample(
        override val source: SourceId,
        override val sourceRevision: Long? = null,
        val metric: ActivityMetric,
        val minuteStart: EventTime,
        val value: Double,
        val sourceChannel: String? = null,
    ) : ActivitySourceEvent {
        override val externalId: String
            get() = "${metric.code}:${minuteStart.utcEpochMs}"
        override val eventTime: EventTime
            get() = minuteStart
        override val isDeleted: Boolean
            get() = false
    }

    data class Session(
        override val source: SourceId,
        override val externalId: String,
        override val sourceRevision: Long? = null,
        val start: EventTime,
        val endUtcMs: Long,
        val type: ActivityType,
        val intensity: ActivityIntensity? = null,
        val note: String? = null,
    ) : ActivitySourceEvent {
        override val eventTime: EventTime
            get() = start
        override val isDeleted: Boolean
            get() = false
    }

    data class SessionDeleted(
        override val source: SourceId,
        override val externalId: String,
        override val sourceRevision: Long? = null,
        override val eventTime: EventTime,
    ) : ActivitySourceEvent {
        override val isDeleted: Boolean
            get() = true
    }
}
