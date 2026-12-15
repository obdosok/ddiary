package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits

/**
 * Insulin dose as handed to persistence by [InsulinEntryService], carrying the catalog-derived
 * category and provenance that storage cannot recompute (ADR 0007; docs/specs/0004-diary.md).
 */
data class InsulinRecord(
    val id: String,
    val insulinId: String,
    val category: InsulinCategory,
    val dose: InsulinUnits,
    val eventTime: EventTime,
    val injectionSite: InjectionSite?,
    val injectionSide: InjectionSide?,
    val isAirShot: Boolean,
    val source: SourceId,
    val externalId: String?,
    val updatedAtMs: Long,
    val sourceRevision: Long? = null,
)
