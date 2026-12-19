package com.ddiary.ui.screen.home

import com.ddiary.domain.SourceId

/** Formatted latest glucose reading rendered in the Home header (UI spec 0006 section 2). */
data class HomeHeaderReading(
    val valueText: String,
    val unitText: String,
    val age: HomeAge,
    val isOutOfRange: Boolean,
    val source: HomeHeaderSource = HomeHeaderSource.FINGERSTICK,
    val freshness: HomeHeaderFreshness = HomeHeaderFreshness.FRESH,
    val syncResult: HeaderSyncResult? = null,
    val sourceTrend: HeaderSourceTrend? = null,
    val sourceId: SourceId? = null,
)
