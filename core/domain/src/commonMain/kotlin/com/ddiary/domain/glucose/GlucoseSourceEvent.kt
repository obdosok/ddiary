package com.ddiary.domain.glucose

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId

/**
 * Source-neutral glucose event: an active reading or a deletion carrying no medical fields
 * (docs/specs/0001-core-domain.md).
 */
sealed interface GlucoseSourceEvent : SourceEvent {
    data class Active(
        override val source: SourceId,
        override val externalId: String,
        override val sourceRevision: Long? = null,
        override val eventTime: EventTime,
        val mgDl: Double,
        val sourceChannel: String? = null,
    ) : GlucoseSourceEvent {
        override val isDeleted: Boolean
            get() = false
    }

    data class Deleted(
        override val source: SourceId,
        override val externalId: String,
        override val sourceRevision: Long? = null,
        override val eventTime: EventTime,
    ) : GlucoseSourceEvent {
        override val isDeleted: Boolean
            get() = true
    }
}
