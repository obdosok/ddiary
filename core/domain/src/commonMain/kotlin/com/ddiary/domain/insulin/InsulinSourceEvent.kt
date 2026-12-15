package com.ddiary.domain.insulin

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId

/** Source-neutral insulin event: an active dose or a deletion carrying no medical fields (docs/specs/0001-core-domain.md). */
sealed interface InsulinSourceEvent : SourceEvent {
    data class Active(
        override val source: SourceId,
        override val externalId: String,
        override val sourceRevision: Long? = null,
        override val eventTime: EventTime,
        val units: InsulinUnits,
        val kind: InsulinKind,
        val product: String,
        val deliveryStatus: InsulinDeliveryStatus,
    ) : InsulinSourceEvent {
        override val isDeleted: Boolean
            get() = false
    }

    data class Deleted(
        override val source: SourceId,
        override val externalId: String,
        override val sourceRevision: Long? = null,
        override val eventTime: EventTime,
    ) : InsulinSourceEvent {
        override val isDeleted: Boolean
            get() = true
    }
}
