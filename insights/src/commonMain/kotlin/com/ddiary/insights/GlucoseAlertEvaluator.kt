package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.glucose.GlucosePlausibilityStatus

/**
 * Alert state machine over standard-visible readings (docs/specs/0007-insights.md §6); it re-folds
 * the window on every [evaluate] and keeps only posting state in memory. Not thread-safe, so the
 * caller serialises [evaluate] and [acknowledge].
 */
class GlucoseAlertEvaluator {
    private var lastPostId = 0L
    private val nextPostId = { ++lastPostId }
    private val low = ThresholdTracker(AlertKind.LOW, RangeStatus.BELOW, nextPostId)
    private val high = ThresholdTracker(AlertKind.HIGH, RangeStatus.ABOVE, nextPostId)
    private val noData = NoDataTracker(nextPostId)

    /**
     * Evaluates at [nowMs] the [readings], the effective [range] under the current [settings] (they may change
     * between calls without resetting episodes); `IMPLAUSIBLE` readings are ignored. [rescueMealTimesMs] holds
     * the event times of the meals of the window with carbohydrate above zero, which pause the low alert.
     */
    fun evaluate(
        readings: AlertReadings,
        range: TargetRange,
        settings: AlertSettings,
        nowMs: Long,
        rescueMealTimesMs: List<Long> = emptyList(),
    ): List<AlertCommand> {
        val sorted = readings.window
            .filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
            .sortedWith(READING_ORDER)
        val newest = readings.latest?.takeIf { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
        val lowConfig = ThresholdConfig(
            enabled = settings.lowEnabled,
            firstDelayMinutes = 0,
            realertMinutes = settings.lowRealertMinutes,
            pauseMinutes = settings.rescuePauseMinutes,
            rescueMealTimesMs = rescueMealTimesMs,
            persistentMinutes = settings.persistentLowMinutes,
        )
        val highConfig = ThresholdConfig(
            settings.highEnabled,
            settings.highFirstAlertDelayMinutes,
            settings.highRealertMinutes,
        )
        return low.update(sorted, range, nowMs, lowConfig) +
            high.update(sorted, range, nowMs, highConfig) +
            noData.update(newest, nowMs, settings.noDataMinutes)
    }

    /** Stops the repeats of the post [postId] of [kind]; ignored unless it is that kind's latest post. */
    fun acknowledge(kind: AlertKind, postId: Long, nowMs: Long) {
        when (kind) {
            AlertKind.LOW -> low.acknowledge(postId, nowMs)
            AlertKind.HIGH -> high.acknowledge(postId, nowMs)
            AlertKind.NO_DATA -> Unit // the no-data alert repeats on its own schedule, acknowledged or not
        }
    }
}
