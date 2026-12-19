package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith

class Type4CommandsTest {
    @Test
    fun encodesSelectionCommands() {
        assertContentEquals(hex("00 A4 04 00 07 D2 76 00 00 85 01 01 00"), Type4Commands.selectNdefApplication())
        assertContentEquals(hex("00 A4 00 0C 02 E1 03"), Type4Commands.selectCapabilityContainer())
        assertContentEquals(hex("00 A4 00 0C 02 E1 04"), Type4Commands.selectNdefFile())
    }

    @Test
    fun encodesReadBinary() {
        assertContentEquals(hex("00 B0 00 00 02"), Type4Commands.readBinary(0, 2))
        assertContentEquals(hex("00 B0 01 02 FF"), Type4Commands.readBinary(0x0102, 255))
        assertContentEquals(hex("00 B0 FF FF 01"), Type4Commands.readBinary(0xFFFF, 1))
    }

    @Test
    fun encodesUpdateBinary() {
        assertContentEquals(hex("00 D6 00 00 02 01 02"), Type4Commands.updateBinary(0, hex("01 02")))
        assertContentEquals(hex("00 D6 01 02 01 FF"), Type4Commands.updateBinary(0x0102, byteArrayOf(0xFF.toByte())))
    }

    @Test
    fun rejectsValuesOutsideTheFieldRanges() {
        assertFailsWith<IllegalArgumentException> { Type4Commands.readBinary(0x10000, 2) }
        assertFailsWith<IllegalArgumentException> { Type4Commands.readBinary(-1, 2) }
        assertFailsWith<IllegalArgumentException> { Type4Commands.readBinary(0, 0) }
        assertFailsWith<IllegalArgumentException> { Type4Commands.readBinary(0, 256) }
        assertFailsWith<IllegalArgumentException> { Type4Commands.updateBinary(0x10000, byteArrayOf(1)) }
        assertFailsWith<IllegalArgumentException> { Type4Commands.updateBinary(0, ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { Type4Commands.updateBinary(0, ByteArray(256)) }
    }
}
