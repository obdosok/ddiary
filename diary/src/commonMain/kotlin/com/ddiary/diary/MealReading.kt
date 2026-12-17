package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MealRecord

/**
 * Stored meal row as handed to persistence by [MealEntryService], carrying the domain
 * [MealRecord] plus provenance and the stream-ready columns that storage cannot recompute
 * (ADR 0007; docs/specs/0003-core-data.md). The portion factor and duration live on the domain
 * [MealRecord]; imported meals have no photo.
 */
data class MealReading(
    val id: String,
    val meal: MealRecord,
    val eventTime: EventTime,
    val externalId: String?,
    val updatedAtMs: Long,
    val sourceRevision: Long? = null,
    val photoFileRef: String? = null,
) {
    val source: SourceId
        get() = meal.source
}
