package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinUnits

/**
 * Observed Home snapshot (docs/specs/0004-diary.md; UI spec 0013). The insulin total is a plain
 * display sum, not an assessment.
 */
data class HomeReadModel(
    val latestGlucose: GlucoseReading?,
    val latestManualGlucose: GlucoseReading?,
    val lastInsulin: InsulinRecord?,
    val insulinLast24h: InsulinUnits,
    val latestRecords: List<HomeRecord>,
)
