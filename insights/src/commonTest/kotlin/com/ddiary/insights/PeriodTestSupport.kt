package com.ddiary.insights

import com.ddiary.diary.GlucoseSample
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

/** Midnight UTC of a synthetic day, plus 12 h: a fixed "now" away from day boundaries. */
internal const val PERIOD_NOW = 20_000L * MS_PER_DAY + 12L * 3_600_000L

internal fun sample(
    utcEpochMs: Long,
    mgDl: Double,
    offsetSec: Int = 0,
    status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
): GlucoseSample = GlucoseSample(utcEpochMs, offsetSec, GlucoseValue.fromMgDl(mgDl), status)

/** A time inside slot [slot] (0 is the newest) of the window ending at [PERIOD_NOW]. */
internal fun slotTime(slot: Int, now: Long = PERIOD_NOW): Long = now - slot * SLOT_MS - 1

internal fun slotSample(
    slot: Int,
    mgDl: Double,
    status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
): GlucoseSample = sample(slotTime(slot), mgDl, status = status)

internal fun metricsOf(
    samples: List<GlucoseSample>,
    period: AnalyticsPeriod = AnalyticsPeriod.DAYS_14,
    range: TargetRange = TargetRange.DEFAULT,
): PeriodMetrics = computePeriodMetrics(samples, range, period, PERIOD_NOW)
