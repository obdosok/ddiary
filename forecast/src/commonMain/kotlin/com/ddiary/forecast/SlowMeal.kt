package com.ddiary.forecast

import com.ddiary.model.CarbsOnBoard

private const val MS_PER_MINUTE = 60_000L

/** Half absorbed this late or later is slow, min. Evidence `hypothesis`: docs/specs/0012-forecast.md rules 6, 10. */
private const val SLOW_HALF_ABSORBED_MINUTES = 140L

/** The former SLOW rule, 2 fat-protein units. Evidence `hypothesis`: docs/specs/0012-forecast.md rules 6, 10. */
private const val SLOW_FAT_PROTEIN_KCAL = 200.0

/**
 * Slow for the band and the backtest groups (docs/specs/0012-forecast.md rules 6 and 10): the parts' summed carbs on
 * board are still at least half at 140 min, or the former SLOW rule holds, so no band is narrower than before.
 */
internal fun ForecastMeal.isSlow(): Boolean {
    if (fatProteinKcal >= SLOW_FAT_PROTEIN_KCAL) return true
    val carbs = carbsGrams
    val at = timeMs + SLOW_HALF_ABSORBED_MINUTES * MS_PER_MINUTE
    return carbs > 0.0 && CarbsOnBoard.at(at, parts) >= carbs / 2.0
}
