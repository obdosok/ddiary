package com.ddiary.forecast

data class ForecastReading(val timeMs: Long, val mgDl: Double) {
    init {
        require(mgDl.isFinite() && mgDl > 0.0) { "mgDl must be finite and positive" }
    }
}
