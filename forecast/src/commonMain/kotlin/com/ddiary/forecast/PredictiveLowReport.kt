package com.ddiary.forecast

/** Release gate of docs/specs/0012-forecast.md rule 9 (owner D334). Evidence `hypothesis` until the owner-data run. */
private const val GATE_MIN_RECALL = 0.8
private const val GATE_MAX_FALSE_ALERTS_PER_DAY = 1.0

/** Predictive-low metrics of a replay; [days] is the span of the replayed readings, at least 1. */
data class PredictiveLowReport(
    val events: Int,
    val detected: Int,
    val alertTimesMs: List<Long>,
    val falseAlerts: Int,
    val days: Double,
) {
    val alerts: Int get() = alertTimesMs.size
    val recall: Double? get() = if (events == 0) null else detected.toDouble() / events
    val falseAlertsPerDay: Double get() = falseAlerts / days
    val meetsReleaseGate: Boolean
        get() {
            val recall = recall
            return recall != null && recall >= GATE_MIN_RECALL && falseAlertsPerDay <= GATE_MAX_FALSE_ALERTS_PER_DAY
        }

    init {
        require(days >= 1.0) { "days must be at least 1" }
    }
}
