package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinUnits

/**
 * Observed Home snapshot (docs/specs/0004-diary.md; UI spec 0013). The insulin and carbohydrate
 * totals are plain display sums over the same 24-hour window (a meal without carbs adds nothing),
 * not an assessment. [lastInsulin] is the newest bolus, never a basal dose. [lastMeal] is the
 * newest active meal, manual or imported.
 */
data class HomeReadModel(
    val latestGlucose: GlucoseReading?,
    val latestManualGlucose: GlucoseReading?,
    val lastInsulin: InsulinRecord?,
    val lastMeal: MealReading?,
    val insulinLast24h: InsulinUnits,
    val carbsLast24h: Double,
    val latestRecords: List<HomeRecord>,
)
