package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SensorSerialTest {
    @Test
    fun allZeroTagGivesZeros() {
        assertEquals("00000000000", SensorSerial.fromTagId(ByteArray(8)).value)
    }

    @Test
    fun usesBytes5DownTo0ForFiveBitGroups() {
        // bytes 5..0 = 0xFF 0x00 .. : first 5-bit group is 11111 -> 'Z' (index 31), then 000 + 00 -> '0'
        val tag = ByteArray(8)
        tag[5] = 0xFF.toByte()
        tag[7] = 0xEE.toByte() // outside the serial bytes, ignored
        val serial = SensorSerial.fromTagId(tag).value
        assertEquals("0Z", serial.substring(0, 2))
        // group 2: bits 5..9 = 111 then 00 11100 = 28 -> 'W'
        assertEquals('W', serial[2])
        assertEquals(11, serial.length)
    }

    @Test
    fun lastGroupIsPaddedWithZeroBits() {
        val tag = ByteArray(8)
        tag[0] = 0x01 // lowest 48-bit bit set -> shifted by 2 -> group value 00100 = 4

        assertEquals('4', SensorSerial.fromTagId(tag).value.last())
    }

    @Test
    fun rejectsWrongTagIdLength() {
        assertFailsWith<IllegalArgumentException> { SensorSerial.fromTagId(ByteArray(7)) }
        assertFailsWith<IllegalArgumentException> { SensorSerial.fromTagId(ByteArray(9)) }
    }
}
