package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

/**
 * A validated glucose reading carrying its classification and provenance, as persisted behind
 * [GlucoseRepository] (docs/specs/0004-diary.md, docs/specs/0003-core-data.md).
 */
data class GlucoseReading(
    val id: String,
    val value: GlucoseValue,
    val status: GlucosePlausibilityStatus,
    val eventTime: EventTime,
    val source: SourceId,
    val externalId: String?,
    val updatedAtMs: Long,
)
