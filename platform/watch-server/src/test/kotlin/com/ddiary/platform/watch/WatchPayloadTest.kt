package com.ddiary.platform.watch

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class WatchPayloadTest {
    private fun input(
        latest: com.ddiary.diary.GlucoseReading?,
        unit: DisplayUnit = DisplayUnit.MG_DL,
        graph: List<com.ddiary.diary.GlucoseReading>? = null,
        extension: WatchExtension = WatchExtension.EMPTY,
    ) = WatchPayloadInput(NOW, unit, latest, graph, batteryPercent = 55, extension = extension)

    private val tail = ",\"treatment\":{},\"pump\":{\"reservoir\":-1,\"iob\":-1,\"bat\":-1},\"external\":{\"time\":0}"

    private fun body(value: String, time: Long, stale: Boolean, mgdl: Boolean) =
        "{\"status\":{\"now\":$NOW,\"isMgdl\":$mgdl,\"bat\":55}," +
            "\"bg\":{\"val\":\"$value\",\"time\":$time,\"isStale\":$stale,\"delta\":\"\",\"trend\":\"NONE\"," +
            "\"isHigh\":false,\"isLow\":false,\"tir\":\"\",\"tirLow\":\"\",\"tirHigh\":\"\"," +
            "\"hypoAlert\":false,\"dim\":false}"

    @Test
    fun freshReadingInMgDlHasExactFieldNames() {
        val time = NOW - 60_000
        val json = buildInfoJson(input(reading(141.6, time)))
        assertEquals(body("142", time, false, true) + "," + tail.drop(1) + "}", json)
    }

    @Test
    fun freshReadingInMmolUsesOneDecimalWithDot() {
        val time = NOW - 60_000
        val json = buildInfoJson(input(reading(126.0, time), DisplayUnit.MMOL_L))
        assertEquals(body("7.0", time, false, false) + "," + tail.drop(1) + "}", json)
    }

    @Test
    fun readingOlderThanFifteenMinutesIsStale() {
        val atLimit = buildInfoJson(input(reading(100.0, NOW - 15 * 60_000L)))
        val past = buildInfoJson(input(reading(100.0, NOW - 15 * 60_000L - 1)))
        assertEquals(true, "\"isStale\":false" in atLimit)
        assertEquals(true, "\"isStale\":true" in past)
    }

    @Test
    fun noReadingIsAnEmptyObject() {
        assertEquals("{}", buildInfoJson(input(null)))
    }

    @Test
    fun graphIsOneNeutralLineWithoutImplausibleReadings() {
        val readings = listOf(
            reading(110.0, NOW - 120_000),
            reading(900.0, NOW - 90_000, GlucosePlausibilityStatus.IMPLAUSIBLE),
            reading(100.0, NOW - 240_000),
        )
        val json = buildInfoJson(input(readings.first(), graph = readings))
        val graph = json.substringAfter("\"graph\":")
        assertEquals(
            "{\"lines\":[{\"name\":\"bg\",\"color\":\"0xBBBBBB\"," +
                "\"points\":[[${NOW - 240_000},100],[${NOW - 120_000},110]]}]," +
                "\"start\":${NOW - GRAPH_WINDOW_MS},\"end\":$NOW,\"fuzzer\":1}}",
            graph,
        )
    }

    @Test
    fun graphValuesFollowTheDisplayUnit() {
        val readings = listOf(reading(126.0, NOW - 60_000))
        val json = buildInfoJson(input(readings.first(), DisplayUnit.MMOL_L, readings))
        assertEquals(true, "\"points\":[[${NOW - 60_000},7.0]]" in json)
    }

    @Test
    fun extensionOverridesRangeFieldsAndReplacesGraphLines() {
        val extension = WatchExtension(
            delta = "+4",
            trend = "FLAT",
            isHigh = true,
            tir = "81",
            tirLow = "4",
            tirHigh = "15",
            graphLines = listOf(WatchLine("high", "0xFF0000", listOf(WatchPoint(NOW - 1000, 190.0)))),
        )
        val readings = listOf(reading(190.0, NOW - 1000))
        val json = buildInfoJson(input(readings.first(), graph = readings, extension = extension))
        assertEquals(true, "\"delta\":\"+4\",\"trend\":\"FLAT\",\"isHigh\":true,\"isLow\":false," in json)
        assertEquals(true, "\"tir\":\"81\"" in json)
        assertEquals(true, "\"tirLow\":\"4\",\"tirHigh\":\"15\"" in json)
        val line = "{\"name\":\"high\",\"color\":\"0xFF0000\",\"points\":[[${NOW - 1000},190]]}"
        assertEquals(true, "\"lines\":[$line]" in json)
    }

    @Test
    fun extensionStringsAreEscaped() {
        val json = buildInfoJson(input(reading(100.0, NOW), extension = WatchExtension(delta = "a\"b\\c")))
        assertEquals(true, "\"delta\":\"a\\\"b\\\\c\"" in json)
    }
}
