package com.ddiary.forecast

import com.ddiary.model.ModelVersion

/** Fewest samples a horizon needs for a personal table. Evidence `hypothesis`; docs/specs/0012-forecast.md rule 6. */
private const val DEFAULT_MIN_SAMPLES = 30

/**
 * Builds a personal table from the ALL group of a backtest. A backtest error is predicted minus actual and the
 * band holds the actual around the prediction, so its edges are the negated 90th and 10th percentiles: a
 * prediction that is too low gets a band above it. Edges widen to a running maximum so the band never narrows
 * with the horizon. Stops at the first horizon below [minSamples]; null when no horizon qualifies (the caller
 * keeps [BandTable.population]).
 */
fun BandTable.Companion.fromBacktest(
    report: BacktestReport,
    version: ModelVersion,
    minSamples: Int = DEFAULT_MIN_SAMPLES,
): BandTable? {
    require(minSamples >= 1) { "minSamples must be at least 1" }
    val stats = BACKTEST_HORIZONS_MINUTES.map { report.stats(BacktestGroup.ALL, it) }
    val qualified = stats.takeWhile { it != null && it.engine.n >= minSamples }.filterNotNull()
    var low = 0.0
    var high = 0.0
    val anchors = qualified.map {
        low = minOf(low, -it.engine.p90)
        high = maxOf(high, -it.engine.p10)
        BandAnchor(it.horizonMinutes, low, high)
    }
    return if (anchors.isEmpty()) null else BandTable(version, listOf(BandAnchor(0, 0.0, 0.0)) + anchors)
}
