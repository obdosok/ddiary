package com.ddiary.platform.watch

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import java.util.Locale

internal const val STALE_AFTER_MS = 15 * 60_000L
internal const val GRAPH_WINDOW_MS = 3 * 60 * 60_000L
private const val NEUTRAL_LINE_NAME = "bg"
private const val NEUTRAL_LINE_COLOR = "0xBBBBBB"

/** Everything one `/info.json` body is made of; `graphReadings` is null unless `graph=1`. */
internal data class WatchPayloadInput(
    val nowMs: Long,
    val unit: DisplayUnit,
    val latest: GlucoseReading?,
    val graphReadings: List<GlucoseReading>?,
    val batteryPercent: Int,
    val extension: WatchExtension,
)

/**
 * The WatchDrip-style `/info.json` body of spec 8.2 (D218): exact field names matter, the owner's watch
 * face reads them. No reading yields `{}`. Treatments, pump and the insulin/forecast fields never appear.
 */
internal fun buildInfoJson(input: WatchPayloadInput): String {
    val latest = input.latest ?: return "{}"
    val mgdl = input.unit == DisplayUnit.MG_DL
    val ext = input.extension
    val time = latest.eventTime.utcEpochMs
    val out = StringBuilder(PAYLOAD_CAPACITY)
    out.append("{\"status\":{\"now\":").append(input.nowMs)
        .append(",\"isMgdl\":").append(mgdl)
        .append(",\"bat\":").append(input.batteryPercent).append("},")
    val shown = if (mgdl) latest.value.mgDl else latest.value.mmolL
    out.append("\"bg\":{\"val\":").appendJsonString(formatValue(shown, input.unit))
        .append(",\"time\":").append(time)
        .append(",\"isStale\":").append(input.nowMs - time > STALE_AFTER_MS)
        .append(",\"delta\":").appendJsonString(ext.delta)
        .append(",\"trend\":").appendJsonString(ext.trend)
        .append(",\"isHigh\":").append(ext.isHigh)
        .append(",\"isLow\":").append(ext.isLow)
        .append(",\"tir\":").appendJsonString(ext.tir)
        .append(",\"tirLow\":").appendJsonString(ext.tirLow)
        .append(",\"tirHigh\":").appendJsonString(ext.tirHigh)
        .append(",\"hypoAlert\":false,\"dim\":false},")
    out.append("\"treatment\":{},\"pump\":{\"reservoir\":-1,\"iob\":-1,\"bat\":-1},\"external\":{\"time\":0}")
    input.graphReadings?.let { readings ->
        val lines = ext.graphLines ?: listOf(neutralLine(readings, input.unit))
        out.append(",\"graph\":{\"lines\":[")
        lines.forEachIndexed { index, line ->
            if (index > 0) out.append(',')
            out.appendLine(line, input.unit)
        }
        out.append("],\"start\":").append(input.nowMs - GRAPH_WINDOW_MS)
            .append(",\"end\":").append(input.nowMs).append(",\"fuzzer\":1}")
    }
    return out.append('}').toString()
}

private const val PAYLOAD_CAPACITY = 4096

private fun neutralLine(readings: List<GlucoseReading>, unit: DisplayUnit): WatchLine = WatchLine(
    name = NEUTRAL_LINE_NAME,
    color = NEUTRAL_LINE_COLOR,
    points = readings
        .filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
        .sortedBy { it.eventTime.utcEpochMs }
        .map { WatchPoint(it.eventTime.utcEpochMs, if (unit == DisplayUnit.MG_DL) it.value.mgDl else it.value.mmolL) },
)

private fun StringBuilder.appendLine(line: WatchLine, unit: DisplayUnit) {
    append("{\"name\":").appendJsonString(line.name)
        .append(",\"color\":").appendJsonString(line.color)
        .append(",\"points\":[")
    line.points.forEachIndexed { index, point ->
        if (index > 0) append(',')
        append('[').append(point.utcEpochMs).append(',').append(formatValue(point.value, unit)).append(']')
    }
    append("]}")
}

/** mg/dL as a whole number, mmol/L with one decimal, always with a dot (spec 8.2). */
private fun formatValue(value: Double, unit: DisplayUnit): String =
    String.format(Locale.ENGLISH, if (unit == DisplayUnit.MG_DL) "%.0f" else "%.1f", value)

private fun StringBuilder.appendJsonString(text: String): StringBuilder {
    append('"')
    for (ch in text) {
        when {
            ch == '"' -> append("\\\"")
            ch == '\\' -> append("\\\\")
            ch < ' ' -> append(String.format(Locale.ROOT, "\\u%04x", ch.code))
            else -> append(ch)
        }
    }
    return append('"')
}
