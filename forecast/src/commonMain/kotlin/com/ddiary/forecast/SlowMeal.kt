package com.ddiary.forecast

import com.ddiary.model.MealTiming

private const val MS_PER_MINUTE = 60_000L

/** Half absorbed this late or later is slow, min. Evidence `hypothesis`: docs/specs/0012-forecast.md rules 6, 10. */
private const val SLOW_HALF_ABSORBED_MINUTES = 140L

/** The former SLOW rule, 2 fat-protein units. Evidence `hypothesis`: docs/specs/0012-forecast.md rules 6, 10. */
private const val SLOW_FAT_PROTEIN_KCAL = 200.0

/**
 * Slow for the band and the backtest groups (docs/specs/0012-forecast.md rules 6 and 10): half of the meal's carbs
 * appear 140 min or later after it, or not within the simulated span (the snapshot's meals all have carbs), or the
 * former SLOW rule holds, which keeps the band of version 2 for the pancake, cheese and bolognese meals of Behavior 14.
 */
internal fun MealTiming.isSlow(): Boolean {
    val half = halfAbsorbedAtMs
    return fatProteinKcal >= SLOW_FAT_PROTEIN_KCAL ||
        half == null ||
        half - timeMs >= SLOW_HALF_ABSORBED_MINUTES * MS_PER_MINUTE
}
