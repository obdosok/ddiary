package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith

class ByteWriterTest {
    @Test
    fun writesBigEndianFields() {
        val bytes = ByteWriter()
            .u8(0xAB).u16(0x1234).u32(0xFFFFFFFFL).lengthPrefixed(hex("01 02")).bytes(hex("09"))
            .toByteArray()
        assertContentEquals(hex("AB 12 34 FF FF FF FF 00 02 01 02 09"), bytes)
    }

    @Test
    fun writesZeroValues() {
        assertContentEquals(hex("00 00 00 00 00 00 00"), ByteWriter().u8(0).u16(0).u32(0).toByteArray())
    }

    @Test
    fun refusesValuesOutsideTheFieldRange() {
        assertFailsWith<IllegalArgumentException> { ByteWriter().u8(256) }
        assertFailsWith<IllegalArgumentException> { ByteWriter().u8(-1) }
        assertFailsWith<IllegalArgumentException> { ByteWriter().u16(0x10000) }
        assertFailsWith<IllegalArgumentException> { ByteWriter().u32(0x1_0000_0000L) }
        assertFailsWith<IllegalArgumentException> { ByteWriter().u32(-1) }
    }
}
