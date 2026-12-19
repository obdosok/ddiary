package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

class AttributeListTest {
    private val twoAttributes = hex("09 28 00 02 01 41 09 2D 00 00")

    @Test
    fun parsesAttributesWithLenPrefixedValues() {
        val decoded = assertIs<AttributeList.Decoded>(AttributeList.parse(twoAttributes, 2))
        assertEquals(2, decoded.attributes.size)
        assertEquals(0x0928, decoded.attributes[0].id)
        assertContentEquals(hex("01 41"), decoded.attributes[0].value)
        assertEquals(0x092D, decoded.attributes[1].id)
        assertContentEquals(ByteArray(0), decoded.attributes[1].value)
    }

    @Test
    fun parsesEmptyList() {
        val decoded = assertIs<AttributeList.Decoded>(AttributeList.parse(ByteArray(0), 0))
        assertEquals(emptyList(), decoded.attributes)
    }

    @Test
    fun rejectsMalformedLists() {
        assertEquals(
            AttributeList.Malformed(AttributeList.Reason.InvalidCount),
            AttributeList.parse(twoAttributes, -1),
        )
        assertEquals(
            AttributeList.Malformed(AttributeList.Reason.LengthOverrun),
            AttributeList.parse(twoAttributes, 3),
        )
        assertEquals(
            AttributeList.Malformed(AttributeList.Reason.TrailingBytes),
            AttributeList.parse(twoAttributes, 1),
        )
        assertEquals(
            AttributeList.Malformed(AttributeList.Reason.LengthOverrun),
            AttributeList.parse(hex("01 00 00 05 AA BB"), 1),
        )
        assertEquals(
            AttributeList.Malformed(AttributeList.Reason.LengthOverrun),
            AttributeList.parse(hex("01 00"), 1),
        )
    }

    @Test
    fun rejectsEveryPrefixOfValidListWithoutThrowing() {
        for (cut in 0 until twoAttributes.size) {
            assertIs<AttributeList.Malformed>(AttributeList.parse(twoAttributes.copyOf(cut), 2))
        }
    }
}
