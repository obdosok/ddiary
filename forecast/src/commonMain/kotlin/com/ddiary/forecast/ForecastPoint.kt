package com.ddiary.forecast

data class ForecastPoint(val timeMs: Long, val mgDl: Double, val lowMgDl: Double, val highMgDl: Double) {
    init {
        require(mgDl.isFinite() && lowMgDl.isFinite() && highMgDl.isFinite()) { "values must be finite" }
        require(lowMgDl <= mgDl && mgDl <= highMgDl) { "band must satisfy low <= central <= high" }
    }
}
