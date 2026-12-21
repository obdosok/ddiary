package com.ddiary.forecast

private const val FAST_TAU_MINUTES = 60.0
private const val SLOW_TAU_MINUTES = 105.0

/**
 * Meal absorption speed class of spec 6.5; [absorptionTauMinutes] feeds `MealCarbs.absorptionTauMinutes` of
 * `:model`. Evidence `research`: the tau values are the Hovorka equivalent of the measured half-absorbed times of
 * about 100 and 175 min (half-time about 1.68 tau), research 0011.
 */
enum class MealSpeedClass(val absorptionTauMinutes: Double) {
    FAST(FAST_TAU_MINUTES),
    SLOW(SLOW_TAU_MINUTES),
}
