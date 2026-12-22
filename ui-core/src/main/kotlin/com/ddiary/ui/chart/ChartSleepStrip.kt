package com.ddiary.ui.chart

import com.ddiary.domain.sleep.SleepStage
import kotlin.math.abs

internal const val CHART_SLEEP_STRIP_HEIGHT_DP = 24
internal const val CHART_SLEEP_TOUCH_DP = 48
private const val HALF = 2f

/** The four stage rows of the strip, top to bottom (UI spec 0018 "Stages"). */
internal enum class ChartSleepLevel { AWAKE, REM, LIGHT, DEEP }

/**
 * The row of a stage. The generic "sleeping" and "out of bed" go to the light and awake rows; an
 * unknown stage has no row and is not drawn, so the strip never claims a stage the source did not give.
 */
internal fun chartSleepLevel(stage: SleepStage): ChartSleepLevel? = when (stage) {
    SleepStage.AWAKE, SleepStage.OUT_OF_BED -> ChartSleepLevel.AWAKE
    SleepStage.REM -> ChartSleepLevel.REM
    SleepStage.LIGHT, SleepStage.SLEEPING -> ChartSleepLevel.LIGHT
    SleepStage.DEEP -> ChartSleepLevel.DEEP
    SleepStage.UNKNOWN -> null
}

/** A stage span clipped to the viewport, as fractions of the plot width. */
internal data class ChartSleepSegment(val level: ChartSleepLevel, val startFraction: Float, val endFraction: Float)

/** A session clipped to the viewport; [segments] is empty for a session without stages (one flat bar). */
internal data class ChartSleepBar(
    val session: ChartSleepSession,
    val startFraction: Float,
    val endFraction: Float,
    val segments: List<ChartSleepSegment>,
) {
    val isFlat: Boolean get() = session.stages.isEmpty()
}

/** Everything the strip painter and its accessibility text need for one viewport. */
internal data class ChartSleepStripState(val bars: List<ChartSleepBar>) {
    val hasStages: Boolean get() = bars.any { !it.isFlat }
}

/** The strip of the viewport, or `null` when the loaded range holds no sleep session at all. */
internal fun chartSleepStrip(data: ChartSleepData, viewport: ChartViewport): ChartSleepStripState? {
    if (data.isEmpty) return null
    val bars = data.sessions
        .filter { it.endUtcMs > viewport.startUtcMs && it.startUtcMs < viewport.endUtcMs }
        .sortedWith(compareBy<ChartSleepSession> { it.startUtcMs }.thenBy { it.id })
        .map { session ->
            ChartSleepBar(
                session = session,
                startFraction = chartXFor(session.startUtcMs.coerceAtLeast(viewport.startUtcMs), viewport, 1f),
                endFraction = chartXFor(session.endUtcMs.coerceAtMost(viewport.endUtcMs), viewport, 1f),
                segments = chartSleepSegments(session, viewport),
            )
        }
    return ChartSleepStripState(bars)
}

private fun chartSleepSegments(session: ChartSleepSession, viewport: ChartViewport): List<ChartSleepSegment> =
    session.stages
        .filter { it.endUtcMs > viewport.startUtcMs && it.startUtcMs < viewport.endUtcMs }
        .mapNotNull { span ->
            val level = chartSleepLevel(span.stage) ?: return@mapNotNull null
            ChartSleepSegment(
                level = level,
                startFraction = chartXFor(span.startUtcMs.coerceAtLeast(viewport.startUtcMs), viewport, 1f),
                endFraction = chartXFor(span.endUtcMs.coerceAtMost(viewport.endUtcMs), viewport, 1f),
            )
        }

/** The strip's plot-space size: plot width, top edge (under the activity band) and the touch-area height. */
internal data class ChartSleepArea(val plotWidth: Float, val top: Float, val touchPx: Float)

/**
 * Bars whose touch area holds the plot-space point. The area starts at the strip top (it never
 * reaches into the plot or the activity band), is [ChartSleepArea.touchPx] tall, and is at least that
 * wide around the bar's centre.
 */
internal fun chartSleepBarHits(
    strip: ChartSleepStripState,
    area: ChartSleepArea,
    x: Float,
    y: Float,
): List<ChartSleepBar> {
    if (y < area.top || y > area.top + area.touchPx) return emptyList()
    return strip.bars.filter { bar ->
        val start = bar.startFraction * area.plotWidth
        val end = bar.endFraction * area.plotWidth
        val half = maxOf((end - start) / HALF, area.touchPx / HALF)
        abs(x - (start + end) / HALF) <= half
    }
}
