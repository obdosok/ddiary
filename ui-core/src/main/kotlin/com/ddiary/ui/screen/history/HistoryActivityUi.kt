package com.ddiary.ui.screen.history

import com.ddiary.domain.EventTime

/** [isManual] sessions open the composer form; imported ones show [detailLines] read-only. */
data class HistoryActivityUi(val isManual: Boolean, val detailLines: List<String>, val start: EventTime)
