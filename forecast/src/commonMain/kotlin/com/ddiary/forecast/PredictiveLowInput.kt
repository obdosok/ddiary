package com.ddiary.forecast

private const val LAST_HOUR_OF_DAY = 23

/** One evaluation's inputs; [localHour] is the user's local hour 0..23 (night hints, spec 6.7). */
data class PredictiveLowInput(
    val result: ForecastResult,
    val currentMgDl: Double,
    val lowBoundMgDl: Double,
    val nowMs: Long,
    val lowEpisodeActive: Boolean,
    val localHour: Int,
) {
    init {
        require(currentMgDl.isFinite() && lowBoundMgDl.isFinite()) { "glucose values must be finite" }
        require(localHour in 0..LAST_HOUR_OF_DAY) { "localHour must be within 0..23" }
    }
}
