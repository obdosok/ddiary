package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinUnits

/** A pen reading skipped because the dose of [source] is already in the diary (docs/specs/0004-diary.md section 2). */
data class PenAlreadyInDiary(val eventTime: EventTime, val units: InsulinUnits, val source: SourceId)
