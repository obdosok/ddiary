package com.ddiary.ui.chart

import com.ddiary.domain.activity.ActivityMetric
import kotlin.math.roundToInt

internal const val CHART_ACTIVITY_STEPS_BIN_MS = 5 * 60_000L

/**
 * Display levels of the steps strip: mean steps per minute from [minMean]; thickness and alpha both
 * rise, so brightness is never the only cue. Display choices only, never intensity zones (UI spec 0018).
 */
internal enum class ChartActivityStepLevel(val minMean: Int, val thicknessDp: Int, val alpha: Float) {
    LEVEL_1(minMean = 10, thicknessDp = 2, alpha = 0.35f),
    LEVEL_2(minMean = 40, thicknessDp = 4, alpha = 0.65f),
    LEVEL_3(minMean = 80, thicknessDp = 6, alpha = 1f),
}

/** The level of a rounded mean, or `null` below the first level (nothing is drawn). */
internal fun chartActivityStepLevel(mean: Int): ChartActivityStepLevel? =
    ChartActivityStepLevel.entries.lastOrNull { mean >= it.minMean }

/** One 5-minute bin of the strip, clipped to the viewport as fractions of the plot width. */
internal data class ChartActivityStepBin(
    val startUtcMs: Long,
    val mean: Int,
    val level: ChartActivityStepLevel,
    val startFraction: Float,
    val endFraction: Float,
)

internal fun chartActivityStepBinStart(utcMs: Long): Long =
    Math.floorDiv(utcMs, CHART_ACTIVITY_STEPS_BIN_MS) * CHART_ACTIVITY_STEPS_BIN_MS

/**
 * Mean steps per minute of each 5-minute bin aligned to the epoch. The mean covers only the minutes
 * that have a sample, so a missing minute never pulls it down (UI spec 0018 "Steps strip").
 */
internal fun chartActivityStepMeans(samples: List<ChartActivitySample>): Map<Long, Int> = samples
    .filter { it.metric == ActivityMetric.STEPS }
    .groupBy { chartActivityStepBinStart(it.utcMs) }
    .mapValues { (_, bin) -> bin.map { it.value }.average().roundToInt() }

/** Bins of [means] at or above the first level that overlap the viewport, in time order. */
internal fun chartActivityStepBins(means: Map<Long, Int>, viewport: ChartViewport): List<ChartActivityStepBin> =
    means.toSortedMap().mapNotNull { (startUtcMs, mean) ->
        val endUtcMs = startUtcMs + CHART_ACTIVITY_STEPS_BIN_MS
        val level = chartActivityStepLevel(mean)
        if (level == null || endUtcMs <= viewport.startUtcMs || startUtcMs >= viewport.endUtcMs) return@mapNotNull null
        ChartActivityStepBin(
            startUtcMs = startUtcMs,
            mean = mean,
            level = level,
            startFraction = chartXFor(startUtcMs.coerceAtLeast(viewport.startUtcMs), viewport, 1f),
            endFraction = chartXFor(endUtcMs.coerceAtMost(viewport.endUtcMs), viewport, 1f),
        )
    }
