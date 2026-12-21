package com.ddiary.forecast

/** Errors at one horizon in mg/dL: [lowError] is the 10th and [highError] the 90th percentile error. */
data class BandAnchor(val minutes: Int, val lowError: Double, val highError: Double) {
    init {
        require(minutes >= 0) { "minutes must not be negative" }
        require(lowError.isFinite() && highError.isFinite()) { "errors must be finite" }
        require(lowError <= 0.0 && highError >= 0.0) { "lowError must be at most 0 and highError at least 0" }
    }
}
