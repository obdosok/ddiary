package com.ddiary.forecast

private const val MS_PER_MINUTE = 60_000L
private const val MS_PER_DAY = 24 * 60 * MS_PER_MINUTE

/** Readings above the bound this long separate two low events. Evidence `hypothesis`; docs/specs/0012-forecast.md. */
private const val EVENT_SEPARATION_MS = 60 * MS_PER_MINUTE

/**
 * An alert is true when a low event starts within this long after it. The alert says "within 20 minutes"; the margin
 * covers the 5-minute grid and the evaluation cadence. Evidence `hypothesis`.
 */
private const val TRUE_ALERT_WINDOW_MS = 30 * MS_PER_MINUTE

/** The hour handed to the evaluator; only the night delivery hint reads it, which the backtest does not score. */
private const val REPLAY_LOCAL_HOUR = 12


/** Replays [PredictiveLowEvaluator] over evaluation points and scores it against the readings that followed. */
object PredictiveLowBacktest {
    /**
     * [cases] are consecutive evaluation points; [actual] is the whole reading series of the period, oldest first.
     * Only each case's context is used; its own `actual` is not.
     */
    fun run(
        engine: GlucoseForecastEngine,
        cases: List<BacktestCase>,
        actual: List<ForecastReading>,
        lowBoundMgDl: Double,
    ): PredictiveLowReport {
        val alerts = alertTimes(engine, cases.sortedBy { it.context.nowMs }, lowBoundMgDl)
        val events = lowEvents(actual, lowBoundMgDl)
        val falseAlerts = alerts.count { alert -> events.none { it - alert in 0..TRUE_ALERT_WINDOW_MS } }
        val detected = events.count { event -> alerts.any { event - it in 0..TRUE_ALERT_WINDOW_MS } }
        val spanMs = (actual.lastOrNull()?.timeMs ?: 0L) - (actual.firstOrNull()?.timeMs ?: 0L)
        val days = maxOf(1.0, spanMs.toDouble() / MS_PER_DAY)
        return PredictiveLowReport(events.size, detected, alerts, falseAlerts, days)
    }

    private fun alertTimes(engine: GlucoseForecastEngine, cases: List<BacktestCase>, lowBound: Double): List<Long> {
        var state = PredictiveLowState.INITIAL
        return cases.mapNotNull { case ->
            val current = case.context.readings.lastOrNull()?.mgDl
            if (current == null) {
                null
            } else {
                val input = PredictiveLowInput(
                    engine.forecast(case.context), current, lowBound, case.context.nowMs, current <= lowBound,
                    REPLAY_LOCAL_HOUR,
                )
                val outcome = PredictiveLowEvaluator.evaluate(input, state)
                state = outcome.state
                if (outcome.alert == null) null else case.context.nowMs
            }
        }
    }

    /** Start times of the maximal runs at or below the bound that follow at least an hour above it. */
    private fun lowEvents(actual: List<ForecastReading>, lowBound: Double): List<Long> {
        val events = mutableListOf<Long>()
        var lastLowMs: Long? = null
        var inRun = false
        for (reading in actual) {
            val low = reading.mgDl <= lowBound
            val previous = lastLowMs
            val separated = previous == null || reading.timeMs - previous >= EVENT_SEPARATION_MS
            if (low && !inRun && separated) {
                events += reading.timeMs
            }
            if (low) lastLowMs = reading.timeMs
            inRun = low
        }
        return events
    }
}
