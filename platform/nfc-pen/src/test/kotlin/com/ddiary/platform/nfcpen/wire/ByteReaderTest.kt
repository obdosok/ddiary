package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ByteReaderTest {
    @Test
    fun readsBigEndianUnsignedValues() {
        val reader = ByteReader(hex("12 34 56 89 AB CD EF"))
        assertEquals(0x12, reader.readU8())
        assertEquals(0x3456, reader.readU16())
        assertEquals(0x89ABCDEFL, reader.readU32())
        assertEquals(0, reader.remaining)
    }

    @Test
    fun returnsNullWithoutAdvancingWhenInputIsShort() {
        val reader = ByteReader(hex("12 34"))
        assertNull(reader.readU32())
        assertEquals(0, reader.position)
        assertEquals(0x1234, reader.readU16())
        assertNull(reader.readU8())
        assertNull(reader.readBytes(1))
        assertFalse(reader.skip(1))
        assertNull(reader.readLengthPrefixed())
        assertTrue(reader.remaining == 0)
    }

    @Test
    fun readsSlicesAndLengthPrefixedValues() {
        val reader = ByteReader(hex("00 02 AA BB 01"))
        assertEquals(2, reader.readU16())
        val value = reader.readBytes(2)
        assertEquals(listOf(0xAA.toByte(), 0xBB.toByte()), value?.toList())
        assertEquals(1, reader.readU8())
        assertNull(reader.readBytes(-1))
    }
}
