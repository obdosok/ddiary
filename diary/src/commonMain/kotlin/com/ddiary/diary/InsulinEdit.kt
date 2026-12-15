package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite

/**
 * Editable fields of a saved insulin dose; identity, provenance, and the record's category stay with
 * the stored record (docs/specs/0004-diary.md).
 */
data class InsulinEdit(
    val insulinId: String,
    val doseUnits: Double,
    val eventTime: EventTime,
    val injectionSite: InjectionSite? = null,
    val injectionSide: InjectionSide? = null,
    val isAirShot: Boolean = false,
)
