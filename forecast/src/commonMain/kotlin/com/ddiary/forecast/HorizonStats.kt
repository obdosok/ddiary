package com.ddiary.forecast

/**
 * The engine and the repeat-the-current-value baseline on the same samples of one horizon; [bandCoverage] is the
 * share of samples whose actual reading lies between the engine's low and high band edges.
 */
data class HorizonStats(
    val horizonMinutes: Int,
    val engine: ErrorStats,
    val baseline: ErrorStats,
    val bandCoverage: Double? = null,
) {
    val betterThanBaseline: Boolean get() = engine.rmse < baseline.rmse
}
