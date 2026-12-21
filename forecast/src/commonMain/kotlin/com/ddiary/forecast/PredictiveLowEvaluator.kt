package com.ddiary.forecast

// Every number below is a `hypothesis` until the T09.12 backtest (docs/specs/0012-forecast.md rule 9).
private const val MS_PER_MINUTE = 60_000L
private const val LOOKAHEAD_MS = 20 * MS_PER_MINUTE
private const val PROXIMITY_MG_DL = 70.0
private const val CONFIRM_WINDOW_MS = 10 * MS_PER_MINUTE
private const val MUTE_MS = 30 * MS_PER_MINUTE
private const val LAST_NIGHT_HOUR = 6

/** Module spec 0012 rule 9: pure decision, no clock, storage or notification API. */
object PredictiveLowEvaluator {
    fun evaluate(input: PredictiveLowInput, state: PredictiveLowState): PredictiveLowOutcome {
        val crossing = crossingPoint(input)
        val muted = state.mutedUntilMs?.let { input.nowMs < it } ?: false
        val lastHit = state.lastHitMs
        val confirmed = lastHit != null && input.nowMs - lastHit in 1..CONFIRM_WINDOW_MS
        val suppressed = crossing == null || muted || input.lowEpisodeActive
        return when {
            suppressed -> PredictiveLowOutcome(null, state.copy(lastHitMs = null))
            !confirmed -> PredictiveLowOutcome(null, state.copy(lastHitMs = input.nowMs))
            else -> fire(input, checkNotNull(crossing))
        }
    }

    private fun fire(input: PredictiveLowInput, crossing: ForecastPoint): PredictiveLowOutcome {
        val minutes = ((crossing.timeMs - input.nowMs) / MS_PER_MINUTE).toInt()
        val alert = PredictiveLowAlert(crossing.mgDl, minutes, input.localHour <= LAST_NIGHT_HOUR)
        return PredictiveLowOutcome(alert, PredictiveLowState(lastHitMs = null, mutedUntilMs = input.nowMs + MUTE_MS))
    }

    private fun crossingPoint(input: PredictiveLowInput): ForecastPoint? {
        val near = input.currentMgDl > input.lowBoundMgDl && input.currentMgDl <= input.lowBoundMgDl + PROXIMITY_MG_DL
        if (!near || input.result.health != ForecastHealth.OK) return null
        return input.result.points.firstOrNull {
            it.timeMs - input.nowMs in 0..LOOKAHEAD_MS && it.mgDl <= input.lowBoundMgDl
        }
    }
}
