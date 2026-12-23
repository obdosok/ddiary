package com.ddiary.forecast

private const val MS_PER_MINUTE = 60_000.0

/** Only readings this recent enter the filter. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 5. */
private const val WINDOW_MINUTES = 60L

/** Measurement standard deviation of a reading, mg/dL. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 5. */
private const val MEASUREMENT_SD_MG_DL = 8.0

/** Rate process noise, (mg/dL/min)^2 per minute. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 5. */
private const val RATE_PROCESS_NOISE = 0.05

/** Initial standard deviation of the rate, mg/dL/min. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 5. */
private const val INITIAL_RATE_SD = 2.0

/** Largest rate the start state may carry, mg/dL/min. Evidence `hypothesis`: docs/specs/0012-forecast.md rule 5. */
private const val MAX_RATE_MG_DL_PER_MIN = 5.0

private const val TWO = 2.0
private const val THREE = 3.0

/** The newest reading (mg/dL) and the smoothed rate (mg/dL per minute); the forecast starts here. */
internal data class ForecastStart(val valueMgDl: Double, val ratePerMinute: Double)

/**
 * Two-state constant-velocity Kalman filter (value and rate, no acceleration term) over irregular readings
 * (docs/specs/0012-forecast.md rule 5, research 0012 Part B). Hand-written 2x2 arithmetic. Only the rate is used:
 * the filtered value lags behind a sharp turn (T09.19).
 */
internal object ReadingSmoother {
    private const val MEASUREMENT_VARIANCE = MEASUREMENT_SD_MG_DL * MEASUREMENT_SD_MG_DL
    private const val INITIAL_RATE_VARIANCE = INITIAL_RATE_SD * INITIAL_RATE_SD

    /** Null when no reading lies within the window ending at [nowMs]. */
    fun smooth(readings: List<ForecastReading>, nowMs: Long): ForecastStart? {
        val recent = readings.filter { it.timeMs in nowMs - WINDOW_MINUTES * MS_PER_MINUTE.toLong()..nowMs }
        val first = recent.firstOrNull()
        if (first == null) return null
        val filter = Filter(first.mgDl)
        var previousMs = first.timeMs
        for (reading in recent.drop(1)) {
            filter.predict((reading.timeMs - previousMs) / MS_PER_MINUTE)
            filter.update(reading.mgDl)
            previousMs = reading.timeMs
        }
        val rate = filter.rate.coerceIn(-MAX_RATE_MG_DL_PER_MIN, MAX_RATE_MG_DL_PER_MIN)
        return ForecastStart(recent.last().mgDl, rate)
    }

    private class Filter(first: Double) {
        private var value = first
        var rate = 0.0
            private set
        private var p00 = MEASUREMENT_VARIANCE
        private var p01 = 0.0
        private var p11 = INITIAL_RATE_VARIANCE

        fun predict(dtMinutes: Double) {
            value += rate * dtMinutes
            val newP00 = p00 + TWO * dtMinutes * p01 + dtMinutes * dtMinutes * p11 +
                RATE_PROCESS_NOISE * dtMinutes * dtMinutes * dtMinutes / THREE
            val newP01 = p01 + dtMinutes * p11 + RATE_PROCESS_NOISE * dtMinutes * dtMinutes / TWO
            p00 = newP00
            p01 = newP01
            p11 += RATE_PROCESS_NOISE * dtMinutes
        }

        fun update(measurement: Double) {
            val innovation = measurement - value
            val gainValue = p00 / (p00 + MEASUREMENT_VARIANCE)
            val gainRate = p01 / (p00 + MEASUREMENT_VARIANCE)
            value += gainValue * innovation
            rate += gainRate * innovation
            val oldP00 = p00
            val oldP01 = p01
            p00 = (1.0 - gainValue) * oldP00
            p01 = (1.0 - gainValue) * oldP01
            p11 -= gainRate * oldP01
        }
    }
}
