package com.ddiary.diary

/**
 * Search predicate behind the repository ports: [query] is trimmed, lower-case and non-blank;
 * repositories match insulin names and injection sites by containing it and add records whose
 * localized event-type word matches a flag (docs/specs/0004-diary.md, docs/specs/0003-core-data.md).
 */
data class HistorySearchFilter(
    val query: String,
    val matchGlucose: Boolean,
    val matchBolus: Boolean,
    val matchBasal: Boolean,
    val matchMeal: Boolean,
    val matchedSites: Set<String>,
)
