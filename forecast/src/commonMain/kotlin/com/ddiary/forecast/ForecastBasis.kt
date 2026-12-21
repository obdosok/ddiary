package com.ddiary.forecast

/** Where the insulin curve of a run comes from; a personal curve does not exist yet (module spec 0012 rule 8). */
enum class InsulinCurveOrigin { DEFAULT, MANUAL }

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
