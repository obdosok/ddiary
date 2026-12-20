package com.ddiary.forecast.cli

/** A logged meal; a null [fatGrams] or [proteinGrams] means unknown. */
data class MealRow(val timeMs: Long, val carbsGrams: Double, val fatGrams: Double?, val proteinGrams: Double?)
