package com.ddiary.forecast

import com.ddiary.domain.glucose.GlucoseValue

private const val MS_PER_MINUTE = 60_000L
private const val MAX_AGE_MS = 20 * MS_PER_MINUTE
private const val FORECAST_HORIZON_MS = 30 * MS_PER_MINUTE
private const val LOW_LIMIT_MG_DL = 70.0
private val LOW_LIMIT = GlucoseValue.fromMgDl(LOW_LIMIT_MG_DL)

/**
 * Whether the Home dextrose row shows (UI spec 0014, D447): the newest reading is at most 20 minutes old and is below
 * 70 mg/dL or `LO`, or the glucose is [falling] and a forecast point within the next 30 minutes is at or below 70.
 * Exactly 70 without a falling forecast hides the row. The row logs what was eaten; this rule never advises.
 */
fun isDextroseRowVisible(
    reading: DextroseReading?,
    falling: Boolean,
    forecast: List<ForecastPoint>,
    nowMs: Long,
): Boolean = reading != null &&
    nowMs - reading.timeMs <= MAX_AGE_MS &&
    (reading.value.isBelowLimit() || (falling && forecast.reachesLimitWithin(nowMs)))

private fun GlucoseValue?.isBelowLimit(): Boolean = this == null || mgDl < LOW_LIMIT.mgDl

private fun List<ForecastPoint>.reachesLimitWithin(nowMs: Long): Boolean =
    any { it.timeMs in nowMs..nowMs + FORECAST_HORIZON_MS && it.mgDl <= LOW_LIMIT.mgDl }
