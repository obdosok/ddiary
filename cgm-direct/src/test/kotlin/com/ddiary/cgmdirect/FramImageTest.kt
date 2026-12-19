package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FramImageTest {
    private val capture = 1_700_000_000_000L

    private fun image(state: Int = 0x03, age: Int = 600, trendNext: Int = 5, historyNext: Int = 3): ByteArray {
        val img = ByteArray(344) { (it * 7).toByte() }
        img[4] = state.toByte()
        img[26] = trendNext.toByte()
        img[27] = historyNext.toByte()
        img[316] = age.toByte()
        img[317] = (age shr 8).toByte()
        stampAll(img)
        return img
    }

    private fun stampAll(img: ByteArray) {
        Libre2Crc.stamp(img, 0, 24)
        Libre2Crc.stamp(img, 24, 296)
        Libre2Crc.stamp(img, 320, 24)
    }

    private fun parsed(img: ByteArray): FramImage =
        assertIs<FramParseResult.Parsed>(FramImage.parse(img, capture)).image

    private fun rejection(img: ByteArray): FramRejection =
        assertIs<FramParseResult.Rejected>(FramImage.parse(img, capture)).reason

    @Test
    fun validImageParses() {
        val p = parsed(image())
        assertEquals(SensorState.Active, p.state)
        assertEquals(600, p.ageMinutes)
        assertEquals(capture, p.captureTimeUtcMs)
    }

    @Test
    fun wrongLengthIsRejected() {
        assertEquals(FramRejection.WrongLength(343), rejection(ByteArray(343)))
        assertEquals(FramRejection.WrongLength(345), rejection(ByteArray(345)))
    }

    @Test
    fun flippedByteInEachRegionFails() {
        val cases = listOf(10 to FramRegion.Header, 100 to FramRegion.Body, 340 to FramRegion.Footer)
        for ((offset, region) in cases) {
            val img = image()
            img[offset] = (img[offset].toInt() xor 0x01).toByte()
            assertEquals(FramRejection.BadCrc(region), rejection(img))
        }
    }

    @Test
    fun flippedCrcByteFails() {
        val img = image()
        img[0] = (img[0].toInt() xor 0x80).toByte()
        assertEquals(FramRejection.BadCrc(FramRegion.Header), rejection(img))
    }

    @Test
    fun everyStateByteMapsIncludingUnknown() {
        val expected = mapOf(
            0x01 to SensorState.NotStarted, 0x02 to SensorState.WarmUp, 0x03 to SensorState.Active,
            0x04 to SensorState.Expired, 0x05 to SensorState.ShutDown, 0x06 to SensorState.Failed,
            0x00 to SensorState.Unknown, 0x07 to SensorState.Unknown, 0xFF to SensorState.Unknown,
        )
        for ((byte, state) in expected) assertEquals(state, parsed(image(state = byte)).state, "byte $byte")
    }

    @Test
    fun ageIsLittleEndianSixteenBit() {
        assertEquals(0x1234, parsed(image(age = 0x1234)).ageMinutes)
        assertEquals(0xFFFF, parsed(image(age = 0xFFFF)).ageMinutes)
    }

    @Test
    fun trendSlotsEndAtCurrentAgeOneMinuteApart() {
        val slots = parsed(image(age = 600, trendNext = 5)).trendSlots
        assertEquals(16, slots.size)
        assertEquals(RingSlot(585, 15), slots.first())
        assertEquals(RingSlot(600, 0), slots.last())
        assertTrue(slots.zipWithNext().all { (a, b) -> b.sensorMinute - a.sensorMinute == 1 })
    }

    @Test
    fun oop2ArrayIndexIsNewestFirstWhateverTheWriteIndex() {
        // OOP2's TrendBg / HistoricBg are newest first (spec 0008 item 12), not in ring order.
        val slots = parsed(image(age = 600, trendNext = 0)).trendSlots
        assertEquals(RingSlot(600, 0), slots.last())
        assertEquals(RingSlot(585, 15), slots.first())
    }

    @Test
    fun historySlotsAreOnFifteenMinuteGrid() {
        // age 610 -> newest history minute 600 (floor(607 / 15) * 15); OOP2 index 0 is the newest
        val slots = parsed(image(age = 610, historyNext = 3)).historySlots
        assertEquals(32, slots.size)
        assertEquals(RingSlot(600, 0), slots.last())
        assertEquals(RingSlot(600 - 31 * 15, 31), slots.first())
        assertTrue(slots.zipWithNext().all { (a, b) -> b.sensorMinute - a.sensorMinute == 15 })
    }

    @Test
    fun newestHistoryMinuteLagsTheFifteenMinuteBoundary() {
        assertEquals(RingSlot(585, 0), parsed(image(age = 602, historyNext = 3)).historySlots.last())
        assertEquals(RingSlot(600, 0), parsed(image(age = 603, historyNext = 3)).historySlots.last())
        assertEquals(RingSlot(600, 0), parsed(image(age = 610, historyNext = 3)).historySlots.last())
    }

    @Test
    fun historyArrayIndexIgnoresTheWriteIndex() {
        assertEquals(0, parsed(image(age = 610, historyNext = 0)).historySlots.last().index)
        val atEnd = parsed(image(age = 610, historyNext = 31)).historySlots
        assertEquals(0, atEnd.last().index)
        assertEquals(31, atEnd.first().index)
    }

    @Test
    fun youngSensorDropsNegativeMinutes() {
        val img = parsed(image(age = 5, trendNext = 6, historyNext = 1))
        assertEquals(6, img.trendSlots.size)
        assertEquals(RingSlot(0, 5), img.trendSlots.first())
        assertEquals(listOf(RingSlot(0, 0)), img.historySlots)
    }

    @Test
    fun veryYoungSensorNeverYieldsNegativeHistoryMinutes() {
        for (age in listOf(2, 5)) {
            val slots = parsed(image(age = age, historyNext = 1)).historySlots
            assertEquals(listOf(RingSlot(0, 0)), slots, "age $age")
        }
    }

    @Test
    fun outOfRangeRingIndexIsRejected() {
        assertEquals(FramRejection.BadRingIndex(FramRing.Trend, 16), rejection(image(trendNext = 16)))
        assertEquals(FramRejection.BadRingIndex(FramRing.History, 32), rejection(image(historyNext = 32)))
    }
}
