package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucoseSourceFlag

/**
 * Source-neutral glucose input shared by manual UI entry and automatic sources, so both take the same
 * single write path (ADR 0007; docs/specs/0004-diary.md).
 */
data class GlucoseInput(
    val mgDl: Double,
    val eventTime: EventTime,
    val source: SourceId,
    val externalId: String? = null,
    val sourceFlag: GlucoseSourceFlag? = null,
    val outOfRangeConfirmed: Boolean = false,
)
