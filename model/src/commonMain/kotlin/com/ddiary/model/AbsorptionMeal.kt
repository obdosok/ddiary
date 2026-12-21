package com.ddiary.model

/** A meal started at [timeMs] that flows in evenly over [durationMinutes] (null or 0: at once). */
data class AbsorptionMeal(
    val timeMs: Long,
    val durationMinutes: Double?,
    val components: List<AbsorptionComponent>,
) {
    init {
        require(durationMinutes == null || (durationMinutes.isFinite() && durationMinutes >= 0.0)) {
            "Meal duration must be null or finite and not negative, got $durationMinutes"
        }
    }
}
