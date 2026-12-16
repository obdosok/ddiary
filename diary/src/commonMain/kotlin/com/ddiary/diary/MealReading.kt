package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MealRecord

/**
 * Stored meal row as handed to persistence by [MealEntryService], carrying the domain
 * [MealRecord] plus provenance and the stream-ready columns that storage cannot recompute
 * (ADR 0007; docs/specs/0003-core-data.md). Imported meals have no portion factor override,
 * duration, or photo; those columns default to `1.0`, `null`, and `null`.
 */
data class MealReading(
    val id: String,
    val meal: MealRecord,
    val eventTime: EventTime,
    val externalId: String?,
    val updatedAtMs: Long,
    val sourceRevision: Long? = null,
    val portionFactor: Double = 1.0,
    val durationMinutes: Int? = null,
    val photoFileRef: String? = null,
) {
    init {
        require(portionFactor.isFinite() && portionFactor > 0.0) {
            "Portion factor must be finite and positive"
        }
        require(durationMinutes == null || durationMinutes >= 0) {
            "Duration must be null or non-negative"
        }
    }

    val source: SourceId
        get() = meal.source
}
