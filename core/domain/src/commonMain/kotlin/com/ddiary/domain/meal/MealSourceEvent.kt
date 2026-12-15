package com.ddiary.domain.meal

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId

/**
 * Source-neutral meal event: an active meal or a deletion carrying no medical fields
 * (docs/specs/0001-core-domain.md).
 */
sealed interface MealSourceEvent : SourceEvent {
    data class Active(
        override val source: SourceId,
        override val externalId: String,
        override val sourceRevision: Long? = null,
        override val eventTime: EventTime,
        val text: String,
        val reportedCarbsGrams: Double? = null,
        val carbsSource: CarbsSource? = null,
        val analysis: String? = null,
        val reportedProteinGrams: Double? = null,
        val reportedFatGrams: Double? = null,
    ) : MealSourceEvent {
        override val isDeleted: Boolean
            get() = false
    }

    data class Deleted(
        override val source: SourceId,
        override val externalId: String,
        override val sourceRevision: Long? = null,
        override val eventTime: EventTime,
    ) : MealSourceEvent {
        override val isDeleted: Boolean
            get() = true
    }
}
