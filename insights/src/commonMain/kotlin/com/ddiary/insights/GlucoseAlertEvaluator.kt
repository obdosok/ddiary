package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.glucose.GlucosePlausibilityStatus

/**
 * Alert state machine over standard-visible readings (docs/specs/0007-insights.md §5); it re-folds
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
     * Evaluates at [nowMs] the recent [window] of readings, the newest reading [latest] (it may be
     * older than the window) and the effective [range] under the current [settings] (they may change between calls
     * without resetting episodes); `IMPLAUSIBLE` readings are ignored. While
     * [AlertSettings.silencedUntilUtcMs] is in the future no `Post` is emitted and every shown alert is cleared once.
     */
    fun evaluate(
        window: List<GlucoseReading>,
        latest: GlucoseReading?,
        range: TargetRange,
        settings: AlertSettings,
        nowMs: Long,
    ): List<AlertCommand> {
        val sorted = window.filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }.sortedWith(READING_ORDER)
        val newest = latest?.takeIf { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
        val lowConfig = ThresholdConfig(settings.lowEnabled, 0, settings.lowRealertMinutes)
        val highConfig = ThresholdConfig(
            settings.highEnabled,
            settings.highFirstAlertDelayMinutes,
            settings.highRealertMinutes,
        )
        val until = settings.silencedUntilUtcMs
        val silenced = until != null && nowMs < until
        val shown = if (silenced) shownKinds() else emptyList()
        val commands = low.update(sorted, range, nowMs, lowConfig) +
            high.update(sorted, range, nowMs, highConfig) +
            noData.update(newest, nowMs, settings.noDataMinutes)
        if (!silenced) return commands
        // Episodes are tracked above, but nothing counts as posted, so the first post after the silence is a new alert.
        low.forgetPost()
        high.forgetPost()
        noData.forgetPost()
        return shown.map { AlertCommand.Clear(it) }
    }

    private fun shownKinds(): List<AlertKind> = listOfNotNull(
        AlertKind.LOW.takeIf { low.isPosted },
        AlertKind.HIGH.takeIf { high.isPosted },
        AlertKind.NO_DATA.takeIf { noData.isPosted },
    )

    /** Stops the repeats of the post [postId] of [kind]; ignored unless it is that kind's latest post. */
    fun acknowledge(kind: AlertKind, postId: Long, nowMs: Long) {
        when (kind) {
            AlertKind.LOW -> low.acknowledge(postId, nowMs)
            AlertKind.HIGH -> high.acknowledge(postId, nowMs)
            AlertKind.NO_DATA -> noData.acknowledge(postId, nowMs)
        }
    }
}
