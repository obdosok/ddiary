package com.ddiary.forecast

data class ForecastMeal(val timeMs: Long, val carbsGrams: Double, val speedClass: MealSpeedClass) {
    init {
        require(carbsGrams.isFinite() && carbsGrams >= 0.0) { "carbsGrams must be finite and not negative" }
    }
}
