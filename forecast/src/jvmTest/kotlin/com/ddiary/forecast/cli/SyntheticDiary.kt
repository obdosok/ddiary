package com.ddiary.forecast.cli

import kotlin.math.PI
import kotlin.math.sin

const val SYNTHETIC_START_MS = 1_700_000_123_456L
private const val FIVE_MINUTES_MS = 300_000L
private const val DAY_MS = 86_400_000L

/** Tiny made-up CSV texts; nothing here is real data. */
object SyntheticDiary {
    const val READINGS_HEADER = "timeMs,mgDl"
    const val MEALS_HEADER = "timeMs,carbsGrams,fatGrams,proteinGrams"
    const val INSULIN_HEADER = "timeMs,units,insulinId"

    /** A sine-like glucose every 5 minutes for [days] days, in whole mg/dL. */
    fun readings(days: Int): String {
        val count = days * (DAY_MS / FIVE_MINUTES_MS).toInt()
        val rows = (0 until count).map { i ->
            val mgDl = 137 + (53 * sin(2 * PI * i / SINE_PERIOD_READINGS)).toInt()
            "${SYNTHETIC_START_MS + i * FIVE_MINUTES_MS},$mgDl"
        }
        return (listOf(READINGS_HEADER) + rows).joinToString("\n")
    }

    /** One meal and one bolus a day, with distinctive numbers. */
    fun meals(days: Int): String =
        (listOf(MEALS_HEADER) + (0 until days).map { "${mealTime(it)},1837,1129,1241" }).joinToString("\n")

    fun insulin(days: Int): String =
        (listOf(INSULIN_HEADER) + (0 until days).map { "${mealTime(it)},4.13,novorapid" }).joinToString("\n")

    private fun mealTime(day: Int) = SYNTHETIC_START_MS + day * DAY_MS + MEAL_OFFSET_MS

    private const val SINE_PERIOD_READINGS = 120.0
    private const val MEAL_OFFSET_MS = 8 * 3_600_000L
}
