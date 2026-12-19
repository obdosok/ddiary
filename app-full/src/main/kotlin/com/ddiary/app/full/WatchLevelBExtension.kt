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
import kotlinx.coroutines.flow.first

/**
 * The `full` watch extension (T11.35, spec 8.2): one read of the `:insights` Level B state per request,
 * mapped by `:ui-full`. The readings carry no source trend, so the app trend always applies.
 */
internal fun LevelBWiring.watchExtension(readings: WatchReadings, clock: Clock): suspend () -> WatchExtension = {
    val now = clock.nowUtcEpochMs()
    val unit = readings.displayUnit().first()
    val windowStart = now - GRAPH_WINDOW_MS
    val graph = readings.between(windowStart, now + 1).first()
        .filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
        .map { WatchGraphReading(it.eventTime.utcEpochMs, it.value, it.status) }
    toWatchExtension(
        fields = watchFields(
            status = observeLatestRangeStatus().first(),
            trend = observeGlucoseTrend().first(),
            timeInRange = observeTimeInRange().first(),
            unit = unit,
        ),
        lines = watchGraphLines(graph, observeTargetRange().first(), unit, windowStart),
    )
}

internal fun toWatchExtension(fields: WatchFields, lines: List<WatchGraphLine>) = WatchExtension(
    delta = fields.delta,
    trend = fields.trend,
    isHigh = fields.isHigh,
    isLow = fields.isLow,
    tir = fields.tir,
    tirLow = fields.tirLow,
    tirHigh = fields.tirHigh,
    graphLines = lines.map { line ->
        WatchLine(line.name, line.color, line.points.map { WatchPoint(it.first, it.second) })
    },
)
