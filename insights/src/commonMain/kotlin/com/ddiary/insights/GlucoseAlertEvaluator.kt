package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.glucose.GlucosePlausibilityStatus

/**
 * Alert state machine over standard-visible readings (docs/specs/0007-insights.md §5); it re-folds
 * the window on every [evaluate] and keeps only posting state in memory. Not thread-safe, so the
 * caller serialises [evaluate] and [acknowledge].
 */
class GlucoseAlertEvaluator(settings: AlertSettings = AlertSettings()) {
    private var lastPostId = 0L
    private val nextPostId = { ++lastPostId }
    private val low = ThresholdTracker(AlertKind.LOW, RangeStatus.BELOW, 0, settings.lowRealertMinutes, nextPostId)
    private val high = ThresholdTracker(
        AlertKind.HIGH,
        RangeStatus.ABOVE,
        settings.highFirstAlertDelayMinutes,
        settings.highRealertMinutes,
        nextPostId,
    )
    private val noData = NoDataTracker(settings.noDataMinutes, nextPostId)

    /**
     * Evaluates at [nowMs] the recent [window] of readings, the newest reading [latest] (it may be
     * older than the window) and the effective [range]; `IMPLAUSIBLE` readings are ignored.
     */
    fun evaluate(
        window: List<GlucoseReading>,
        latest: GlucoseReading?,
        range: TargetRange,
        nowMs: Long,
    ): List<AlertCommand> {
        val sorted = window.filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }.sortedWith(READING_ORDER)
        val newest = latest?.takeIf { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
        return low.update(sorted, range, nowMs) + high.update(sorted, range, nowMs) + noData.update(newest, nowMs)
    }

    /** Stops the repeats of the post [postId] of [kind]; ignored unless it is that kind's latest post. */
    fun acknowledge(kind: AlertKind, postId: Long, nowMs: Long) {
        when (kind) {
            AlertKind.LOW -> low.acknowledge(postId, nowMs)
            AlertKind.HIGH -> high.acknowledge(postId, nowMs)
            AlertKind.NO_DATA -> noData.acknowledge(postId, nowMs)
        }
    }
}
