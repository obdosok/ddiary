package com.ddiary.forecast

import com.ddiary.model.ModelSnapshot

private const val MAX_HORIZON_MINUTES = 240

/** Everything an engine may read; built by `:app-full` from the ports. [readings] are oldest first. */
data class ForecastContext(
    val nowMs: Long,
    val readings: List<ForecastReading>,
    val snapshot: ModelSnapshot,
    val meals: List<ForecastMeal>,
    val hypotheticalDoses: List<HypotheticalDose> = emptyList(),
    val horizonMinutes: Int = MAX_HORIZON_MINUTES,
    val extras: Map<String, Double> = emptyMap(),
) {
    init {
        require(readings.zipWithNext().all { (a, b) -> a.timeMs <= b.timeMs }) { "readings must be oldest first" }
        require(horizonMinutes in 1..MAX_HORIZON_MINUTES) { "horizonMinutes must be within 1..240" }
        require(extras.values.all { it.isFinite() }) { "extras must be finite" }
    }
}
