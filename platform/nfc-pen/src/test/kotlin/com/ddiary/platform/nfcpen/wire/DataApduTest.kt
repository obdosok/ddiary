package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class DataApduTest {
    @Test
    fun exposesUsedDataChoiceCodes() {
        assertEquals(0x0101, DataApdu.CONFIRMED_EVENT_REPORT)
        assertEquals(0x0201, DataApdu.CONFIRMED_EVENT_REPORT_RESPONSE)
        assertEquals(0x0103, DataApdu.GET)
        assertEquals(0x0203, DataApdu.GET_RESPONSE)
        assertEquals(0x0107, DataApdu.CONFIRMED_ACTION)
        assertEquals(0x0207, DataApdu.CONFIRMED_ACTION_RESPONSE)
    }

    @Test
    fun encodesAndParsesInvokeIdAndChoice() {
        val encoded = DataApdu.encode(0x1234, DataApdu.CONFIRMED_EVENT_REPORT_RESPONSE, hex("AA BB"))
        assertContentEquals(hex("00 08 12 34 02 01 00 02 AA BB"), encoded)
        val decoded = assertIs<DataApdu.Decoded>(DataApdu.parse(encoded))
        assertEquals(0x1234, decoded.invokeId)
        assertEquals(0x0201, decoded.choice)
        assertContentEquals(hex("AA BB"), decoded.data)
    }

    @Test
    fun encodesAndParsesEmptyData() {
        val encoded = DataApdu.encode(1, DataApdu.GET, ByteArray(0))
        assertContentEquals(hex("00 06 00 01 01 03 00 00"), encoded)
        val decoded = assertIs<DataApdu.Decoded>(DataApdu.parse(encoded))
        assertEquals(1, decoded.invokeId)
        assertEquals(0x0103, decoded.choice)
        assertContentEquals(ByteArray(0), decoded.data)
    }

    @Test
    fun rejectsMalformedLayouts() {
        assertEquals(
            DataApdu.Malformed(DataApdu.Reason.TooShort),
            DataApdu.parse(hex("00 06 00 01 01 03")),
        )
        assertEquals(
            DataApdu.Malformed(DataApdu.Reason.TooShort),
            DataApdu.parse(hex("00 05 00 01 01 03 00 00")),
        )
        assertEquals(
            DataApdu.Malformed(DataApdu.Reason.LengthOverrun),
            DataApdu.parse(hex("00 09 00 01 01 03 00 03 AA BB")),
        )
        assertEquals(
            DataApdu.Malformed(DataApdu.Reason.TrailingBytes),
            DataApdu.parse(hex("00 08 12 34 02 01 00 02 AA BB 00")),
        )
        assertEquals(
            DataApdu.Malformed(DataApdu.Reason.LengthMismatch),
            DataApdu.parse(hex("00 08 12 34 02 01 00 01 AA BB")),
        )
    }

    @Test
    fun rejectsInvalidEncodingArguments() {
        assertFailsWith<IllegalArgumentException> { DataApdu.encode(0x10000, 0x0101, ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { DataApdu.encode(0, 0x10000, ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { DataApdu.encode(0, 0x0101, ByteArray(0xFFFA)) }
    }

    @Test
    fun rejectsEveryPrefixOfValidDataApduWithoutThrowing() {
        val valid = DataApdu.encode(0x1234, DataApdu.CONFIRMED_EVENT_REPORT, hex("AA BB"))
        for (cut in 0 until valid.size) {
            assertIs<DataApdu.Malformed>(DataApdu.parse(valid.copyOf(cut)))
        }
    }
}
