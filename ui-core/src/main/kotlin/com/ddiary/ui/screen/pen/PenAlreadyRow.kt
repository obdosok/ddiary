package com.ddiary.ui.screen.pen

import com.ddiary.domain.SourceId

/** One "already in the diary" row of the Result state; it has no switch (UI spec 0009 section 3). */
data class PenAlreadyRow(val timeText: String, val doseText: String, val source: SourceId)
