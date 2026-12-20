package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

internal const val ALERT_BASE_MS = 1_000_000_000L

internal fun alertMinute(n: Int): Long = ALERT_BASE_MS + n * MINUTE_MS

internal fun alertReading(
    minute: Int,
    mgDl: Double,
    status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
): GlucoseReading = GlucoseReading(
    id = "r$minute-$mgDl",
    value = GlucoseValue.fromMgDl(mgDl),
    status = status,
    eventTime = EventTime(utcEpochMs = alertMinute(minute), utcOffsetSeconds = 0),
    source = SourceId.CGM_DIRECT,
    externalId = null,
    updatedAtMs = 1_000L,
)

/** Feeds readings to an evaluator the way the use case does: a growing window and its newest reading. */
internal class AlertHarness(
    settings: AlertSettings = AlertSettings(),
    var range: TargetRange? = TargetRange.DEFAULT,
) {
    private val evaluator = GlucoseAlertEvaluator(settings)
    private val readings = mutableListOf<GlucoseReading>()

    fun add(minute: Int, mgDl: Double, status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK) {
        readings += alertReading(minute, mgDl, status)
    }

    fun at(minute: Int): List<AlertCommand> {
        val visible = readings.filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
        return evaluator.evaluate(visible, visible.maxByOrNull { it.eventTime.utcEpochMs }, range, alertMinute(minute))
    }

    fun acknowledge(kind: AlertKind, minute: Int) = evaluator.acknowledge(kind, alertMinute(minute))
}

internal fun List<AlertCommand>.posts(kind: AlertKind): List<AlertCommand.Post> =
    filterIsInstance<AlertCommand.Post>().filter { it.kind == kind }

internal fun List<AlertCommand>.hasClear(kind: AlertKind): Boolean =
    filterIsInstance<AlertCommand.Clear>().any { it.kind == kind }
