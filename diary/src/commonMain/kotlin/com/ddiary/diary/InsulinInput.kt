package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite

/**
 * Source-neutral insulin input shared by manual entry and automatic sources, so both take the same
 * single write path (ADR 0007; docs/specs/0004-diary.md).
 */
data class InsulinInput(
    val insulinId: String,
    val doseUnits: Double,
    val eventTime: EventTime,
    val source: SourceId,
    val externalId: String? = null,
    val injectionSite: InjectionSite? = null,
    val injectionSide: InjectionSide? = null,
    val isAirShot: Boolean = false,
    val duplicateConfirmed: Boolean = false,
)
