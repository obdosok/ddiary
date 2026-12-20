package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

internal const val ALERT_BASE_MS = 1_000_000_000L

internal fun alertMinute(n: Int): Long = ALERT_BASE_MS + n * MINUTE_MS

internal fun alertReadingAt(
    utcEpochMs: Long,
    mgDl: Double,
    status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
): GlucoseReading = GlucoseReading(
    id = "r$utcEpochMs-$mgDl",
    value = GlucoseValue.fromMgDl(mgDl),
    status = status,
    eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
    source = SourceId.CGM_DIRECT,
    externalId = null,
    updatedAtMs = 1_000L,
)

internal fun alertReading(
    minute: Int,
    mgDl: Double,
    status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
): GlucoseReading = alertReadingAt(alertMinute(minute), mgDl, status)

/** Feeds an evaluator the way the use case does: the recent window and readings up to 60 s ahead. */
internal class AlertHarness(
    var settings: AlertSettings = AlertSettings(),
    var range: TargetRange = TargetRange.DEFAULT,
) {
    private val evaluator = GlucoseAlertEvaluator()
    private val readings = mutableListOf<GlucoseReading>()

    fun add(minute: Int, mgDl: Double, status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK) {
        readings += alertReading(minute, mgDl, status)
    }

    fun addAtMs(utcEpochMs: Long, mgDl: Double) {
        readings += alertReadingAt(utcEpochMs, mgDl)
    }

    /** Adds a reading of [mgDl] every [step] minutes from [from] to [to] inclusive. */
    fun feed(from: Int, to: Int, mgDl: Double, step: Int = 5) {
        (from..to step step).forEach { add(it, mgDl) }
    }

    fun at(minute: Int, mealMs: List<Long> = emptyList()): List<AlertCommand> {
        val nowMs = alertMinute(minute)
        val known = readings.filter { it.eventTime.utcEpochMs <= nowMs + FUTURE_READING_TOLERANCE_MS }
        val window = known.filter { it.eventTime.utcEpochMs >= nowMs - ALERT_WINDOW_MS }
        return evaluator.evaluate(
            AlertReadings(window, known.maxByOrNull { it.eventTime.utcEpochMs }),
            range,
            settings,
            nowMs,
            mealMs,
        )
    }

    fun acknowledge(kind: AlertKind, postId: Long, minute: Int) =
        evaluator.acknowledge(kind, postId, alertMinute(minute))
}

internal fun List<AlertCommand>.posts(kind: AlertKind): List<AlertCommand.Post> =
    filterIsInstance<AlertCommand.Post>().filter { it.kind == kind }

internal fun List<AlertCommand>.hasClear(kind: AlertKind): Boolean =
    filterIsInstance<AlertCommand.Clear>().any { it.kind == kind }
