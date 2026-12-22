package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.platform.watch.GRAPH_WINDOW_MS
import com.ddiary.platform.watch.WatchExtension
import com.ddiary.platform.watch.WatchLine
import com.ddiary.platform.watch.WatchPoint
import com.ddiary.platform.watch.WatchReadings
import com.ddiary.ui.full.home.WatchFields
import com.ddiary.ui.full.home.WatchGraphLine
import com.ddiary.ui.full.home.WatchGraphReading
import com.ddiary.ui.full.home.watchFields
import com.ddiary.ui.full.home.watchGraphLines
import com.ddiary.ui.full.home.withForecastLines
import kotlinx.coroutines.flow.first

/**
 * The `full` watch extension (T11.35, spec 8.2): one read of the `:insights` Level B state per request,
 * mapped by `:ui-full`, with the alert flag and the Level F values of [levelF] (T11.36). The readings carry no
 * source trend, so the app trend always applies.
 */
internal fun LevelBWiring.watchExtension(
    readings: WatchReadings,
    clock: Clock,
    levelF: WatchLevelFSources,
): suspend () -> WatchExtension = {
    val now = clock.nowUtcEpochMs()
    val unit = readings.displayUnit().first()
    val windowStart = now - GRAPH_WINDOW_MS
    val graph = readings.between(windowStart, now + 1).first()
        .filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
        .map { WatchGraphReading(it.eventTime.utcEpochMs, it.value, it.status) }
    val latestMs = readings.latest().first()?.eventTime?.utcEpochMs
    val values = levelF.values(now, clock.currentUtcOffsetSeconds(), latestMs, unit)
    toWatchExtension(
        fields = watchFields(
            status = observeLatestRangeStatus().first(),
            trend = observeGlucoseTrend().first(),
            timeInRange = observeTimeInRange().first(),
            unit = unit,
        ),
        lines = watchGraphLines(graph, observeTargetRange().first(), unit, windowStart),
        levelF = values,
    )
}

internal fun toWatchExtension(
    fields: WatchFields,
    lines: List<WatchGraphLine>,
    levelF: WatchLevelFValues = WatchLevelFValues(),
) = WatchExtension(
    delta = fields.delta,
    trend = fields.trend,
    isHigh = fields.isHigh,
    isLow = fields.isLow,
    tir = fields.tir,
    tirLow = fields.tirLow,
    tirHigh = fields.tirHigh,
    graphLines = withForecastLines(lines, levelF.forecast.lines).map { line ->
        WatchLine(line.name, line.color, line.points.map { WatchPoint(it.first, it.second) })
    },
    hypoAlert = levelF.hypoAlert,
    predictIob = levelF.predictIob,
    predictBwp = levelF.hint,
    graphEnd = levelF.forecast.endMs,
)
