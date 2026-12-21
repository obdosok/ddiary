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

    private fun treatmentOf(
        treatment: WatchTreatment = WatchTreatment.NONE,
        extension: WatchExtension = WatchExtension.EMPTY,
    ) = buildInfoJson(
        WatchPayloadInput(NOW, DisplayUnit.MG_DL, reading(120.0, NOW - 1000), null, 55, extension, treatment),
    ).substringAfter("\"treatment\":").substringBefore(",\"pump\"")

    @Test
    fun treatmentIsEmptyWhenEverythingIsAbsent() {
        assertEquals("{}", treatmentOf())
    }

    @Test
    fun bolusAndMealAreServedWithTheirFieldNames() {
        val treatment = WatchTreatment(WatchBolus(4.5, NOW - 60_000), WatchMeal("45 g", NOW - 120_000))
        assertEquals(
            "{\"insulin\":4.5,\"time\":${NOW - 60_000},\"food\":\"45 g\",\"foodTime\":${NOW - 120_000}}",
            treatmentOf(treatment),
        )
        assertEquals("{\"insulin\":2.0,\"time\":5}", treatmentOf(WatchTreatment(WatchBolus(2.0, 5))))
        assertEquals("{\"food\":\"9 g\",\"foodTime\":6}", treatmentOf(WatchTreatment(meal = WatchMeal("9 g", 6))))
    }

    @Test
    fun levelFValuesAreServedAfterTheTreatmentAndAbsentOnesAreOmitted() {
        val extension = WatchExtension(predictIob = "1.2u", predictBwp = "in 1 h ~140 (110–170)")
        assertEquals(
            "{\"predictIOB\":\"1.2u\",\"predictBWP\":\"in 1 h ~140 (110–170)\"}",
            treatmentOf(extension = extension),
        )
        assertEquals("{\"predictIOB\":\"1.2u\"}", treatmentOf(extension = WatchExtension(predictIob = "1.2u")))
        val both = treatmentOf(WatchTreatment(WatchBolus(1.0, 7)), WatchExtension(predictIob = "0.0u"))
        assertEquals("{\"insulin\":1.0,\"time\":7,\"predictIOB\":\"0.0u\"}", both)
    }

    @Test
    fun emptyExtensionServesNoLevelBOrFField() {
        val json = buildInfoJson(
            WatchPayloadInput(
                NOW, DisplayUnit.MG_DL, reading(120.0, NOW - 1000), emptyList(), 55, WatchExtension.EMPTY,
                WatchTreatment(WatchBolus(1.0, 7), WatchMeal("9 g", 6)),
            ),
        )
        assertEquals(false, "predict" in json)
        assertEquals(true, "\"hypoAlert\":false" in json)
    }

    @Test
    fun hypoAlertFollowsTheExtension() {
        val json = buildInfoJson(
            input(reading(60.0, NOW - 1000), extension = WatchExtension(hypoAlert = true)),
        )
        assertEquals(true, "\"hypoAlert\":true,\"dim\":false" in json)
    }

    @Test
    fun forecastLinesAndGraphEndFollowTheExtension() {
        val readings = listOf(reading(110.0, NOW - 60_000))
        val line = WatchLine("predict", "0xBB86FC", listOf(WatchPoint(NOW + 300_000, 120.0)))
        val withEnd = buildInfoJson(
            input(
                readings.first(),
                graph = readings,
                extension = WatchExtension(graphLines = listOf(line), graphEnd = NOW + 300_000),
            ),
        )
        assertEquals(true, "\"end\":${NOW + 300_000}," in withEnd)
        val drawn = "{\"name\":\"predict\",\"color\":\"0xBB86FC\",\"points\":[[${NOW + 300_000},120]]}"
        assertEquals(true, drawn in withEnd)
        val without = buildInfoJson(input(readings.first(), graph = readings))
        assertEquals(true, "\"end\":$NOW," in without)
    }
}
