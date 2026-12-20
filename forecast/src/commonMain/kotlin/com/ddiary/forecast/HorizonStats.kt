package com.ddiary.forecast

/** The engine and the repeat-the-current-value baseline on the same samples of one horizon. */
data class HorizonStats(val horizonMinutes: Int, val engine: ErrorStats, val baseline: ErrorStats) {
    val betterThanBaseline: Boolean get() = engine.rmse < baseline.rmse
}
