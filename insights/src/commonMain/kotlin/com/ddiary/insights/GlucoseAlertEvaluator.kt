package com.ddiary.insights

import com.ddiary.diary.GlucoseReading

/**
 * Pure alert state machine over standard-visible readings (docs/specs/0007-insights.md §5); not
 * thread-safe, so the caller serialises [evaluate] and [acknowledge]. State is in memory only.
 */
class GlucoseAlertEvaluator(settings: AlertSettings = AlertSettings()) {
    private val low = ThresholdTracker(AlertKind.LOW, RangeStatus.BELOW, 0, settings.lowRealertMinutes)
    private val high = ThresholdTracker(
        AlertKind.HIGH,
        RangeStatus.ABOVE,
        settings.highFirstAlertDelayMinutes,
        settings.highRealertMinutes,
    )
    private val noData = NoDataTracker(settings.noDataMinutes)

    /**
     * Evaluates at [nowMs] the recent [window] of readings, the newest reading [latest] (it may be
     * older than the window) and the user's [range]; `null` [range] disables low and high alerts.
     */
    fun evaluate(
        window: List<GlucoseReading>,
        latest: GlucoseReading?,
        range: TargetRange?,
        nowMs: Long,
    ): List<AlertCommand> = low.update(window, range, nowMs) +
        high.update(window, range, nowMs) +
        noData.update(latest, nowMs)

    /** Stops the unacknowledged 5-minute repeats of the current [kind] alert. */
    fun acknowledge(kind: AlertKind, nowMs: Long) {
        when (kind) {
            AlertKind.LOW -> low.acknowledge(nowMs)
            AlertKind.HIGH -> high.acknowledge(nowMs)
            AlertKind.NO_DATA -> noData.acknowledge(nowMs)
        }
    }
}
