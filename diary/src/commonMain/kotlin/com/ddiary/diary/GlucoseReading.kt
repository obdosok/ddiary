package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

/**
 * Glucose reading as handed to persistence by [GlucoseEntryService], carrying the classification and
 * provenance that storage cannot recompute (ADR 0007; docs/specs/0004-diary.md).
 */
data class GlucoseReading(
    val id: String,
    val value: GlucoseValue,
    val status: GlucosePlausibilityStatus,
    val eventTime: EventTime,
    val source: SourceId,
    val externalId: String?,
    val updatedAtMs: Long,
    val sourceRevision: Long? = null,
    val sourceChannel: String? = null,
)
