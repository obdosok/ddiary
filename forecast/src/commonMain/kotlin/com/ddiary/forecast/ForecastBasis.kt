package com.ddiary.forecast

/**
 * What a run rested on, for the UI to say so: the origin of the insulin curve and the age in whole minutes of the
 * newest reading the run saw (`null` without a reading). Carries no dose, time or action (module spec 0012 rule 2).
 */
data class ForecastBasis(val curveOrigin: InsulinCurveOrigin, val newestReadingAgeMinutes: Int?) {
    init {
        require(newestReadingAgeMinutes == null || newestReadingAgeMinutes >= 0) {
            "newestReadingAgeMinutes must not be negative"
        }
    }
}
