package com.ddiary.diary

import com.ddiary.domain.insulin.InjectionSite

/**
 * Localized words and site labels of a History search, passed by the UI so `:diary` stays free of
 * Android resources (docs/specs/ui/0004-history-and-edit.md).
 */
data class HistorySearchTerms(
    val bolus: String,
    val basal: String,
    val insulin: String,
    val glucose: String,
    val fingerstick: String,
    val meal: String,
    val siteLabels: Map<InjectionSite, String>,
)
