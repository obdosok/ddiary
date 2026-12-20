package com.ddiary.insights

import com.ddiary.diary.GlucoseSample
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.math.min
import kotlin.math.sqrt

private const val VERY_LOW_MG_DL = 54.0
private const val VERY_HIGH_MG_DL = 250.0
private const val MIN_GMI_SLOTS = 2880
private const val MIN_COVERAGE = 0.70
private const val GMI_PERCENT_BASE = 3.31
private const val GMI_PERCENT_SLOPE = 0.02392
private const val GMI_MMOL_MOL_BASE = 12.71
private const val GMI_MMOL_MOL_SLOPE = 4.70587
private const val PERCENT = 100.0

/**
 * Pure period analytics over `[now - N days, now)` (docs/specs/0007-insights.md §5): newest own
 * sample per five-minute slot, the shared 10-minute carry-forward, bands, mean, CV, GMI, coverage
 * and the AGP. [samples] are the automatic standard-visible samples of that window.
 */
internal fun computePeriodMetrics(
    samples: List<GlucoseSample>,
    range: TargetRange,
    period: AnalyticsPeriod,
    nowUtcEpochMs: Long,
): PeriodMetrics {
    val windowStart = nowUtcEpochMs - period.days * MS_PER_DAY
    val own = ownSamplesBySlot(samples, period.days * SLOT_COUNT, windowStart, nowUtcEpochMs)
    val filled = carryForward(own).filterNotNull()
    val ownSamples = own.filterNotNull()
    val totalSlots = own.size
    val coverage = filled.size.toDouble() / totalSlots
    if (filled.isEmpty()) {
        return emptyMetrics(period, range, windowStart, nowUtcEpochMs)
    }
    val bands = bandsOf(filled, range)
    val mean = filled.sumOf { it.value.mgDl } / filled.size
    val sd = sqrt(filled.sumOf { (it.value.mgDl - mean) * (it.value.mgDl - mean) } / filled.size)
    val hasGmi = filled.size >= MIN_GMI_SLOTS
    return PeriodMetrics(
        period = period,
        targetRange = range,
        windowStartUtcMs = windowStart,
        windowEndUtcMs = nowUtcEpochMs,
        sufficiency = sufficiencyOf(coverage, period),
        coverage = coverage,
        daysWithData = min(ownSamples.map(::localDay).toSet().size, period.days),
        filledSlots = filled.size,
        inRange = bands.inRange,
        below = bands.below,
        veryLow = bands.veryLow,
        above = bands.above,
        veryHigh = bands.veryHigh,
        meanMgDl = mean,
        cvPercent = sd / mean * PERCENT,
        gmiPercent = if (hasGmi) GMI_PERCENT_BASE + GMI_PERCENT_SLOPE * mean else null,
        gmiMmolPerMol = if (hasGmi) {
            GMI_MMOL_MOL_BASE + GMI_MMOL_MOL_SLOPE * (mean / GlucoseValue.MG_DL_PER_MMOL_L)
        } else {
            null
        },
        agp = buildAgp(ownSamples),
    )
}

/** Slot 0 is the newest; a slot keeps its newest sample, the later one in list order at a tie. */
internal fun ownSamplesBySlot(
    samples: List<GlucoseSample>,
    slotCount: Int,
    windowStart: Long,
    nowUtcEpochMs: Long,
): Array<GlucoseSample?> {
    val own = arrayOfNulls<GlucoseSample>(slotCount)
    for (sample in samples) {
        val time = sample.utcEpochMs
        if (time < windowStart || time >= nowUtcEpochMs) continue
        val slot = ((nowUtcEpochMs - 1 - time) / SLOT_MS).toInt()
        val current = own[slot]
        if (current == null || time >= current.utcEpochMs) own[slot] = sample
    }
    return own
}

private fun sufficiencyOf(coverage: Double, period: AnalyticsPeriod): Sufficiency = when {
    coverage < MIN_COVERAGE -> Sufficiency.LOW_COVERAGE
    period == AnalyticsPeriod.DAYS_7 -> Sufficiency.SHORT_PERIOD
    else -> Sufficiency.ENOUGH
}

private class Bands(
    val inRange: Double,
    val below: Double,
    val veryLow: Double,
    val above: Double,
    val veryHigh: Double,
)

private fun bandsOf(filled: List<GlucoseSample>, range: TargetRange): Bands {
    var inRange = 0
    var below = 0
    var veryLow = 0
    var above = 0
    var veryHigh = 0
    for (sample in filled) {
        when (range.statusOf(sample.value, sample.status)) {
            RangeStatus.IN_RANGE -> inRange++
            RangeStatus.BELOW -> {
                below++
                if (sample.status == GlucosePlausibilityStatus.LO || sample.value.mgDl < VERY_LOW_MG_DL) veryLow++
            }
            RangeStatus.ABOVE -> {
                above++
                if (sample.status == GlucosePlausibilityStatus.HI || sample.value.mgDl > VERY_HIGH_MG_DL) veryHigh++
            }
        }
    }
    val count = filled.size.toDouble()
    return Bands(inRange / count, below / count, veryLow / count, above / count, veryHigh / count)
}

private fun emptyMetrics(
    period: AnalyticsPeriod,
    range: TargetRange,
    windowStart: Long,
    windowEnd: Long,
) = PeriodMetrics(
    period = period,
    targetRange = range,
    windowStartUtcMs = windowStart,
    windowEndUtcMs = windowEnd,
    sufficiency = Sufficiency.NO_DATA,
    coverage = 0.0,
    daysWithData = 0,
    filledSlots = 0,
    inRange = 0.0,
    below = 0.0,
    veryLow = 0.0,
    above = 0.0,
    veryHigh = 0.0,
    meanMgDl = null,
    cvPercent = null,
    gmiPercent = null,
    gmiMmolPerMol = null,
    agp = AmbulatoryGlucoseProfile(List(AGP_BIN_COUNT) { null }),
)
