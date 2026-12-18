package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MealRecord

/**
 * Stored meal row as handed to persistence by [MealEntryService], carrying the domain
 * [MealRecord] plus provenance and the stream-ready columns that storage cannot recompute
 * (ADR 0007; docs/specs/0003-core-data.md). The portion factor and duration live on the domain
 * [MealRecord]; imported meals have no photo. [photoRefs] holds up to [MAX_MEAL_PHOTOS] distinct photo
 * file names in capture order, the first being the cover (docs/specs/0004-diary.md section 11).
 */
data class MealReading(
    val id: String,
    val meal: MealRecord,
    val eventTime: EventTime,
    val externalId: String?,
    val updatedAtMs: Long,
    val sourceRevision: Long? = null,
    val photoRefs: List<String> = emptyList(),
) {
    init {
        require(photoRefs.size <= MAX_MEAL_PHOTOS) { "A meal keeps at most $MAX_MEAL_PHOTOS photos" }
        require(photoRefs.distinct().size == photoRefs.size) { "A meal photo is listed once" }
    }

    val source: SourceId
        get() = meal.source
}

/** Most photos one meal keeps (D187). */
const val MAX_MEAL_PHOTOS = 3
