package com.ddiary.model

/**
 * What the slow-meal rule of spec 0012 rules 6 and 10 reads about one meal with carbs: the whole meal's fat and
 * protein kcal and the time half of its carbs have appeared (null: not within the simulated span).
 */
data class MealTiming(val timeMs: Long, val fatProteinKcal: Double, val halfAbsorbedAtMs: Long?)
