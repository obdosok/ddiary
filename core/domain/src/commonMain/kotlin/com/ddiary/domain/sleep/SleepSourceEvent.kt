package com.ddiary.domain.sleep

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId

/**
 * Source-neutral sleep event. Events carry raw source values, so the import can skip and count
 * the invalid ones instead of failing the batch (docs/specs/0004-diary.md section 13).
 */
sealed interface SleepSourceEvent : SourceEvent {
    data class Session(
        override val source: SourceId,
        override val externalId: String,
        override val sourceRevision: Long? = null,
        val start: EventTime,
        val endUtcMs: Long,
        val stages: List<SleepStageSpan> = emptyList(),
    ) : SleepSourceEvent {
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
    ) : SleepSourceEvent {
        override val isDeleted: Boolean
            get() = true
    }
}
